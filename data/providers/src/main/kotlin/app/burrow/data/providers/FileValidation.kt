package app.burrow.data.providers

import app.burrow.core.model.EditionFormat
import app.burrow.core.model.SourceErrorKind
import java.io.File
import java.io.RandomAccessFile
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

/** Bounded container checks. A reader must still validate content before rendering it. */
internal fun validatePublicationEnvelope(
    file: File,
    format: EditionFormat,
    checkCancelled: () -> Unit = {},
) {
    val header = file.inputStream().use { it.readAtMost(16) }
    val valid =
        when (format) {
            EditionFormat.PDF ->
                header.size >= 5 && header.copyOfRange(0, 5).contentEquals("%PDF-".toByteArray())
            EditionFormat.EPUB -> validEpub(file, checkCancelled)
            EditionFormat.AZW3 -> validKf8(file)
            EditionFormat.M4B -> validAudioMp4(file, checkCancelled)
            EditionFormat.MP3 ->
                header.size >= 3 &&
                    (header.copyOfRange(0, 3).contentEquals("ID3".toByteArray()) ||
                        (header[0] == 0xff.toByte() && (header[1].toInt() and 0xe0) == 0xe0))
            EditionFormat.UNKNOWN -> false
        }
    if (!valid)
        throw ProviderException(
            SourceErrorKind.INVALID_RESPONSE,
            "File does not match the advertised publication format",
        )
}

private fun validEpub(file: File, checkCancelled: () -> Unit): Boolean =
    try {
        ZipFile(file).use { zip ->
            if (zip.size() !in 2..20_000 || zip.getEntry("META-INF/encryption.xml") != null)
                return false
            val names = mutableSetOf<String>()
            val entries = zip.entries()
            var total = 0L
            var first = true
            while (entries.hasMoreElements()) {
                checkCancelled()
                val entry = entries.nextElement()
                if (
                    !names.add(entry.name) ||
                        entry.name.startsWith('/') ||
                        entry.name.contains('\\') ||
                        entry.name.split('/').any { it == ".." } ||
                        entry.size < 0
                )
                    return false
                if (first && (entry.name != "mimetype" || entry.method != ZipEntry.STORED))
                    return false
                first = false
                if (entry.size > 128L * 1024 * 1024) return false
                total += entry.size
                if (total > 512L * 1024 * 1024) return false
            }
            val mime = zip.getEntry("mimetype") ?: return false
            val container = zip.getEntry("META-INF/container.xml") ?: return false
            if (mime.size != 20L || container.size !in 1..65_536) return false
            zip.getInputStream(mime).use {
                it.readAtMost(21).contentEquals("application/epub+zip".toByteArray())
            }
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

private fun validKf8(file: File): Boolean =
    try {
        RandomAccessFile(file, "r").use { input ->
            if (input.length() < 86) return false
            input.seek(60)
            val type = ByteArray(8).also(input::readFully)
            if (!type.contentEquals("BOOKMOBI".toByteArray())) return false
            input.seek(76)
            if (input.readUnsignedShort() < 1) return false
            val record = input.readInt().toLong() and 0xffffffffL
            if (record < 86 || record > input.length() - 40) return false
            input.seek(record)
            input.readUnsignedShort() // compression
            if (input.readUnsignedShort() != 0) return false // reserved PalmDOC field
            input.seek(record + 12)
            if (input.readUnsignedShort() != 0) return false // encrypted PalmDOC
            input.seek(record + 16)
            if (input.readInt() != 0x4d4f4249) return false
            val size = input.readInt().toLong() and 0xffffffffL
            if (size < 24 || size > input.length() - record - 16) return false
            input.seek(record + 36)
            input.readInt() == 8 // conservative KF8; dual-format MOBI is not advertised as AZW3
        }
    } catch (_: Exception) {
        false
    }

private fun validAudioMp4(file: File, checkCancelled: () -> Unit): Boolean =
    try {
        RandomAccessFile(file, "r").use { input ->
            var ftyp = false
            var audio = false
            var audioDescription = false
            var mediaData = false
            var forbidden = false
            var boxes = 0
            fun scan(start: Long, end: Long, depth: Int) {
                if (depth > 8) throw IllegalArgumentException("MP4 nesting limit")
                var at = start
                while (at < end) {
                    checkCancelled()
                    if (++boxes > 50_000 || end - at < 8)
                        throw IllegalArgumentException("Invalid MP4 boxes")
                    input.seek(at)
                    var size = input.readInt().toLong() and 0xffffffffL
                    val type = String(ByteArray(4).also(input::readFully), Charsets.US_ASCII)
                    var header = 8L
                    if (size == 1L) {
                        if (end - at < 16) throw IllegalArgumentException()
                        size = input.readLong()
                        header = 16
                    }
                    if (size == 0L) size = end - at
                    if (size < header || size > end - at)
                        throw IllegalArgumentException("Invalid MP4 size")
                    when (type) {
                        "ftyp" -> if (at == 0L && size >= 16) ftyp = true
                        "mdat" -> if (size > header) mediaData = true
                        "moov",
                        "trak",
                        "mdia",
                        "minf",
                        "stbl" -> scan(at + header, at + size, depth + 1)
                        "hdlr" ->
                            if (size >= header + 12) {
                                input.seek(at + header + 8)
                                when (
                                    String(ByteArray(4).also(input::readFully), Charsets.US_ASCII)
                                ) {
                                    "soun" -> audio = true
                                    "vide" -> forbidden = true
                                }
                            }
                        "stsd" ->
                            if (size >= header + 8) {
                                input.seek(at + header + 4)
                                val count = input.readInt().toLong() and 0xffffffffL
                                if (count !in 1..128)
                                    throw IllegalArgumentException("Sample description limit")
                                var sampleAt = at + header + 8
                                repeat(count.toInt()) {
                                    checkCancelled()
                                    if (sampleAt > at + size - 8)
                                        throw IllegalArgumentException(
                                            "Truncated sample description"
                                        )
                                    input.seek(sampleAt)
                                    val sampleSize = input.readInt().toLong() and 0xffffffffL
                                    if (sampleSize < 8 || sampleSize > at + size - sampleAt)
                                        throw IllegalArgumentException("Invalid sample size")
                                    val codec =
                                        String(
                                            ByteArray(4).also(input::readFully),
                                            Charsets.US_ASCII,
                                        )
                                    if (codec in setOf("enca", "drms", "encv")) forbidden = true
                                    if (codec in setOf("mp4a", "alac", "Opus", "ac-3", "ec-3"))
                                        audioDescription = true
                                    sampleAt += sampleSize
                                }
                            }
                    }
                    at += size
                }
            }
            scan(0, input.length(), 0)
            ftyp && audio && audioDescription && mediaData && !forbidden
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }
