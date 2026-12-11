package app.burrow.data.providers

import app.burrow.core.model.*
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.*
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class DownloadTest {
    private class Fixture : AutoCloseable {
        val certificate = HeldCertificate.Builder().addSubjectAlternativeName("localhost").build()
        val server =
            MockWebServer().apply {
                useHttps(
                    HandshakeCertificates.Builder()
                        .heldCertificate(certificate)
                        .build()
                        .sslSocketFactory()
                )
                start()
            }
        val trust =
            HandshakeCertificates.Builder().addTrustedCertificate(certificate.certificate).build()
        val transport =
            OkHttpClient.Builder()
                .sslSocketFactory(trust.sslSocketFactory(), trust.trustManager)
                .addInterceptor {
                    it.proceed(
                        it.request()
                            .newBuilder()
                            .header("Authorization", "should-never-leave")
                            .header("Cookie", "private=fixture")
                            .build()
                    )
                }
                .build()
        val downloader = AuthorizedDownloader(transport)
        val directory = Files.createTempDirectory("burrow-transfer-test").toFile()
        val target = File(directory, "book.pdf")

        fun candidate(size: Long? = null) =
            EditionCandidate(
                "fixture",
                "edition-1",
                "Authorized fixture",
                emptyList(),
                EditionFormat.PDF,
                sizeBytes = size,
                matchConfidence = MatchConfidence.LOW,
                downloadUri = server.url("/book").toString(),
            )

        fun authorization(candidate: EditionCandidate) =
            AuthorizationProvenance(
                "Test-owned fixture",
                1,
                candidate.sourceId,
                candidate.sourceWorkId,
                requireNotNull(candidate.downloadUri),
            )

        override fun close() {
            server.close()
            directory.deleteRecursively()
        }
    }

    @Test
    fun httpsDownloadCompletesWithoutLeakingInjectedHeaders() = runBlocking {
        Fixture().use { fixture ->
            val bytes = "%PDF-1.7\nfixture\n%%EOF".toByteArray()
            fixture.server.enqueue(
                MockResponse.Builder()
                    .body(Buffer().write(bytes))
                    .addHeader("Content-Type", "application/pdf")
                    .build()
            )
            val candidate = fixture.candidate(bytes.size.toLong())
            fixture.downloader.download(
                candidate,
                fixture.authorization(candidate),
                fixture.target,
                1024,
            )
            assertArrayEquals(bytes, fixture.target.readBytes())
            assertEquals(listOf("book.pdf"), fixture.directory.listFiles()!!.map { it.name })
            val request = requireNotNull(fixture.server.takeRequest(1, TimeUnit.SECONDS))
            assertNull(request.headers["Authorization"])
            assertNull(request.headers["Cookie"])
        }
    }

    @Test
    fun existingUserFileIsPreservedWithoutNetworkRequest() = runBlocking {
        Fixture().use { fixture ->
            fixture.target.writeText("existing user file")
            val candidate = fixture.candidate()
            try {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    1024,
                )
                fail("Existing file must be preserved")
            } catch (_: java.io.IOException) {}
            assertEquals("existing user file", fixture.target.readText())
            assertEquals(0, fixture.server.requestCount)
        }
    }

    @Test
    fun redirectsAreNotFollowed() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(
                MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", fixture.server.url("/other"))
                    .build()
            )
            val candidate = fixture.candidate()
            try {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    1024,
                )
                fail("Redirect must be reviewed")
            } catch (error: ProviderException) {
                assertEquals(SourceErrorKind.UNAVAILABLE, error.kind)
            }
            assertEquals(1, fixture.server.requestCount)
            assertTrue(fixture.directory.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun chunkedOversizedAndLengthMismatchNeverCommit() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(
                MockResponse.Builder().chunkedBody("%PDF-1.7" + "x".repeat(128), 8).build()
            )
            var candidate = fixture.candidate()
            try {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    32,
                )
                fail("Expected size failure")
            } catch (error: ProviderException) {
                assertEquals(SourceErrorKind.TOO_LARGE, error.kind)
            }
            assertTrue(fixture.directory.listFiles()!!.isEmpty())
            fixture.server.enqueue(MockResponse.Builder().body("%PDF-1.7 fixture").build())
            candidate = fixture.candidate(100)
            try {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    1024,
                )
                fail("Expected edition-length mismatch")
            } catch (error: ProviderException) {
                assertEquals(SourceErrorKind.INVALID_RESPONSE, error.kind)
            }
            assertTrue(fixture.directory.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun cancellationDuringBodyReadCancelsCallAndCleansTemporaryFile() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(
                MockResponse.Builder()
                    .body("%PDF-1.7 delayed")
                    .bodyDelay(3, TimeUnit.SECONDS)
                    .build()
            )
            val candidate = fixture.candidate()
            val job = launch {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    1024,
                )
            }
            withContext(Dispatchers.IO) {
                assertNotNull(fixture.server.takeRequest(2, TimeUnit.SECONDS))
            }
            delay(100)
            job.cancelAndJoin()
            withTimeout(1000) {
                while (fixture.transport.dispatcher.runningCallsCount() != 0) delay(10)
            }
            assertTrue(fixture.directory.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun htmlResponseIsNotAcceptedAsPublication() = runBlocking {
        Fixture().use { fixture ->
            fixture.server.enqueue(
                MockResponse.Builder()
                    .body("<html>Login</html>")
                    .addHeader("Content-Type", "text/html")
                    .build()
            )
            val candidate = fixture.candidate()
            try {
                fixture.downloader.download(
                    candidate,
                    fixture.authorization(candidate),
                    fixture.target,
                    1024,
                )
                fail("Expected content failure")
            } catch (error: ProviderException) {
                assertEquals(SourceErrorKind.INVALID_RESPONSE, error.kind)
            }
            assertTrue(fixture.directory.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun formatValidationSeparatesMp4AudioFromVideoAndMp3() {
        val audio = audioMp4(listOf("mp4a"))
        checkEnvelope(audio, EditionFormat.M4B, true)
        checkEnvelope(audio, EditionFormat.MP3, false)
        checkEnvelope(
            audio.copyOf().also { bytes ->
                val at = String(bytes, Charsets.ISO_8859_1).indexOf("soun")
                "vide".toByteArray().copyInto(bytes, at)
            },
            EditionFormat.M4B,
            false,
        )
        checkEnvelope("ID3not-m4b".toByteArray(), EditionFormat.M4B, false)
        checkEnvelope(byteArrayOf(0, 1, 2), EditionFormat.M4B, false)
    }

    @Test
    fun encryptedLaterSampleDescriptionIsRejected() {
        checkEnvelope(audioMp4(listOf("mp4a", "enca")), EditionFormat.M4B, false)
        checkEnvelope(audioMp4(listOf("mp4a", "drms")), EditionFormat.M4B, false)
        checkEnvelope(audioMp4(emptyList()), EditionFormat.M4B, false)
    }

    @Test
    fun azw3RequiresKf8AndRejectsEncryptedOrLegacyMobi() {
        val bytes = ByteArray(128)
        val data = ByteBuffer.wrap(bytes)
        "BOOKMOBI".toByteArray().copyInto(bytes, 60)
        data.putShort(76, 1)
        data.putInt(78, 88)
        data.putShort(88, 1)
        "MOBI".toByteArray().copyInto(bytes, 104)
        data.putInt(108, 24)
        data.putInt(124, 8)
        checkEnvelope(bytes, EditionFormat.AZW3, true)
        data.putInt(124, 6)
        checkEnvelope(bytes, EditionFormat.AZW3, false)
        data.putInt(124, 8)
        data.putShort(100, 1)
        checkEnvelope(bytes, EditionFormat.AZW3, false)
    }

    @Test
    fun epubEnvelopeRejectsTraversalAndEncryptedMetadata() {
        fun epub(extra: String? = null): ByteArray {
            val output = ByteArrayOutputStream()
            ZipOutputStream(output).use { zip ->
                val mime = "application/epub+zip".toByteArray()
                zip.putNextEntry(
                    ZipEntry("mimetype").apply {
                        method = ZipEntry.STORED
                        size = mime.size.toLong()
                        compressedSize = size
                        crc = CRC32().apply { update(mime) }.value
                    }
                )
                zip.write(mime)
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("META-INF/container.xml"))
                zip.write("<container/>".toByteArray())
                zip.closeEntry()
                if (extra != null) {
                    zip.putNextEntry(ZipEntry(extra))
                    zip.write("test".toByteArray())
                    zip.closeEntry()
                }
            }
            return output.toByteArray()
        }
        checkEnvelope(epub(), EditionFormat.EPUB, true)
        checkEnvelope(epub("../unsafe"), EditionFormat.EPUB, false)
        checkEnvelope(epub("META-INF/encryption.xml"), EditionFormat.EPUB, false)
    }

    private fun checkEnvelope(bytes: ByteArray, format: EditionFormat, valid: Boolean) {
        val file = Files.createTempFile("burrow-envelope", ".fixture").toFile()
        try {
            file.writeBytes(bytes)
            if (valid) validatePublicationEnvelope(file, format)
            else
                assertThrows(ProviderException::class.java) {
                    validatePublicationEnvelope(file, format)
                }
        } finally {
            file.delete()
        }
    }

    private fun audioMp4(codecs: List<String>): ByteArray {
        val descriptions =
            ByteArrayOutputStream()
                .also { out ->
                    DataOutputStream(out).use { stream ->
                        stream.writeInt(0)
                        stream.writeInt(codecs.size)
                        codecs.forEach { stream.write(box(it, ByteArray(28))) }
                    }
                }
                .toByteArray()
        val media =
            box("hdlr", ByteArray(8) + "soun".toByteArray() + ByteArray(12)) +
                box("minf", box("stbl", box("stsd", descriptions)))
        return box("ftyp", "M4A ".toByteArray() + ByteArray(4)) +
            box("moov", box("trak", box("mdia", media))) +
            box("mdat", byteArrayOf(1, 2, 3))
    }

    private fun box(type: String, data: ByteArray): ByteArray =
        ByteArrayOutputStream()
            .also { stream ->
                DataOutputStream(stream).use {
                    it.writeInt(data.size + 8)
                    it.writeBytes(type)
                    it.write(data)
                }
            }
            .toByteArray()
}
