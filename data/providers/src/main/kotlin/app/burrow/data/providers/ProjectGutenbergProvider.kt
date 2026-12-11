package app.burrow.data.providers

import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.EditionFormat
import app.burrow.core.model.MatchConfidence
import app.burrow.core.model.SourceCapability
import app.burrow.core.model.SourceErrorKind
import app.burrow.core.model.SourceStatus
import java.io.StringReader
import java.net.URI
import java.net.URLEncoder
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** Search Project Gutenberg's official OPDS feed; resolve only a selected edition's direct file. */
class ProjectGutenbergProvider(
    transport: OkHttpClient = defaultClient(),
    private val minimumRequestIntervalMillis: Long = 2_000,
) : AcquisitionProvider, AcquisitionLinkResolver {
    private val client =
        transport
            .newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
    override val info =
        AcquisitionSourceInfo(
            id = "project-gutenberg",
            name = "Project Gutenberg",
            capabilities =
                setOf(SourceCapability.SEARCH, SourceCapability.RESOLVE, SourceCapability.DOWNLOAD),
            status = SourceStatus.AVAILABLE,
            statusMessage = "Public-domain catalog; copyright status varies by country",
        )

    private val requestPace = Mutex()
    private var lastRequestAtNanos = 0L

    init {
        require(minimumRequestIntervalMillis in 0..60_000)
    }

    override suspend fun search(query: AcquisitionQuery): List<EditionCandidate> {
        val terms = listOfNotNull(query.title, query.author).joinToString(" ")
        val encoded = URLEncoder.encode(terms, Charsets.UTF_8.name())
        val uri = URI("$SEARCH_URI?query=$encoded")
        return parseSearch(get(uri))
    }

    /** Resolve one explicitly selected catalog record to a format link advertised in its feed. */
    override suspend fun resolve(
        candidate: EditionCandidate,
        format: EditionFormat,
    ): EditionCandidate {
        require(candidate.sourceId == info.id) { "Edition belongs to another provider" }
        require(format == EditionFormat.EPUB || format == EditionFormat.AZW3) {
            "Project Gutenberg EPUB and AZW3 links are supported"
        }
        val detailUri =
            candidate.metadataUri?.let(::URI)?.takeIf(::isOfficialGutenbergUri)
                ?: throw ProviderException(
                    SourceErrorKind.INVALID_RESPONSE,
                    "Catalog record has no verified Project Gutenberg detail link",
                )
        val ebookId = detailUri.path.substringAfterLast('/').removeSuffix(".opds")
        if (!ebookId.matches(Regex("[1-9][0-9]{0,8}"))) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Catalog record has an invalid ebook identifier",
            )
        }
        if (candidate.sourceWorkId.substringBefore(':') != ebookId) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Catalog detail link does not match the selected ebook",
            )
        }
        val resolved = parseAcquisition(get(detailUri), ebookId, format)
        val directUri = resolveDirectDownload(resolved.uri, ebookId, format)
        return candidate.copy(
            sourceWorkId = "$ebookId:${format.name.lowercase()}",
            format = format,
            sizeBytes = resolved.length,
            downloadUri = directUri.toASCIIString(),
            providerOrigin = ORIGIN,
            attribution = "Project Gutenberg ebook $ebookId; ${resolved.rights}",
        )
    }

    internal fun parseSearch(body: String): List<EditionCandidate> {
        val root = parseAtom(body)
        return root.directElements("entry").mapNotNull { entry ->
            val title = entry.directElement("title")?.textContent?.trim().orEmpty()
            if (title.isBlank()) return@mapNotNull null
            val detailLink =
                entry
                    .directElements("link")
                    .firstOrNull {
                        it.getAttribute("rel") == SUBSECTION_REL &&
                            it.getAttribute("type").startsWith("application/atom+xml")
                    }
                    ?.getAttribute("href")
                    ?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            val detailUri = safeOfficialUri(detailLink, URI(SEARCH_URI))
            val id = detailUri.path.substringAfterLast('/').removeSuffix(".opds")
            if (!id.matches(Regex("[1-9][0-9]{0,8}"))) return@mapNotNull null
            val content = entry.directElement("content")?.textContent?.trim().orEmpty()
            val author = content.takeIf { it.isNotBlank() }
            EditionCandidate(
                sourceId = info.id,
                sourceWorkId = id,
                title = title,
                authors = author?.let(::listOf).orEmpty(),
                format = EditionFormat.UNKNOWN,
                language = null,
                matchConfidence = MatchConfidence.LOW,
                downloadUri = null,
                metadataUri = detailUri.toASCIIString(),
                attribution = "Project Gutenberg catalog record $id",
            )
        }
    }

    internal fun parseAcquisition(
        body: String,
        ebookId: String,
        format: EditionFormat,
    ): AcquisitionLink {
        val root = parseAtom(body)
        val entry =
            root.directElements("entry").firstOrNull()
                ?: throw ProviderException(
                    SourceErrorKind.INVALID_RESPONSE,
                    "Project Gutenberg detail feed has no book entry",
                )
        val entryId = entry.directElement("id")?.textContent.orEmpty()
        if (!entryId.startsWith("urn:gutenberg:$ebookId:")) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg detail record does not match the selected ebook",
            )
        }
        val rights = entry.directElement("rights")?.textContent?.trim().orEmpty()
        val links = entry.directElements("link")
        val matchingLink =
            links.firstOrNull { link ->
                val rel = link.getAttribute("rel")
                val type = link.getAttribute("type").substringBefore(';').trim().lowercase()
                val href = link.getAttribute("href")
                rel == ACQUISITION_REL && typeMatchesFormat(type, href, format)
            }
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "Project Gutenberg does not advertise the selected $format format",
                )
        val href = matchingLink.getAttribute("href")
        val uri = safeOfficialUri(href, URI("$ORIGIN/ebooks/$ebookId.opds"))
        if (!isAdvertisedFormatPath(uri, ebookId, format)) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg acquisition path does not match the selected ebook and format",
            )
        }
        val length = matchingLink.getAttribute("length").toLongOrNull()?.takeIf { it > 0 }
        return AcquisitionLink(
            uri,
            length,
            rights.ifBlank { "No record-specific rights statement supplied" },
        )
    }

    /** Resolve Gutenberg's known redirect to its direct cache file before the strict downloader. */
    private suspend fun resolveDirectDownload(
        uri: URI,
        ebookId: String,
        format: EditionFormat,
    ): URI {
        if (!isAdvertisedFormatPath(uri, ebookId, format)) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg advertised an unexpected file path",
            )
        }
        paceRequests()
        val request =
            Request.Builder()
                .url(uri.toASCIIString())
                .head()
                .header("User-Agent", USER_AGENT)
                .build()
        val response = executeBounded(client, request, 0)
        val direct =
            when (response.code) {
                in 300..399 -> {
                    val location =
                        response.headers["Location"]
                            ?: throw ProviderException(
                                SourceErrorKind.INVALID_RESPONSE,
                                "Project Gutenberg returned a redirect without a destination",
                            )
                    safeOfficialUri(location, uri)
                }
                in 200..299 -> uri
                else ->
                    throw ProviderException(
                        SourceErrorKind.UNAVAILABLE,
                        "Project Gutenberg could not verify the selected file (HTTP ${response.code})",
                    )
            }
        if (!isDirectFilePath(direct, ebookId, format)) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg redirect does not match the selected ebook file",
            )
        }
        return direct
    }

    internal fun isAdvertisedFormatPath(uri: URI, ebookId: String, format: EditionFormat): Boolean {
        if (!isOfficialGutenbergUri(uri) || uri.rawQuery != null) return false
        val path =
            Regex(
                "/ebooks/$ebookId\\.epub(?:3)?(?:\\.(?:images|noimages))?",
                RegexOption.IGNORE_CASE,
            )
        return when (format) {
            EditionFormat.EPUB -> path.matches(uri.path)
            EditionFormat.AZW3 -> uri.path.equals("/ebooks/$ebookId.azw3", true)
            else -> false
        }
    }

    internal fun isDirectFilePath(uri: URI, ebookId: String, format: EditionFormat): Boolean {
        if (!isOfficialGutenbergUri(uri) || uri.rawQuery != null) return false
        return when (format) {
            EditionFormat.EPUB ->
                Regex("/cache/epub/$ebookId/pg$ebookId(?:-images)?\\.epub", RegexOption.IGNORE_CASE)
                    .matches(uri.path)
            EditionFormat.AZW3 ->
                Regex("/cache/epub/$ebookId/pg$ebookId(?:-images)?\\.azw3", RegexOption.IGNORE_CASE)
                    .matches(uri.path)
            else -> false
        }
    }

    private suspend fun get(uri: URI): String {
        if (!isOfficialGutenbergUri(uri)) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Request is outside the official Project Gutenberg host",
            )
        }
        paceRequests()
        val request =
            Request.Builder()
                .url(uri.toASCIIString())
                .header("Accept", "application/atom+xml;profile=opds-catalog, application/atom+xml")
                .header("User-Agent", USER_AGENT)
                .build()
        val response = executeBounded(client, request, RESPONSE_LIMIT_BYTES)
        if (response.code in 300..399) {
            throw ProviderException(
                SourceErrorKind.UNAVAILABLE,
                "Project Gutenberg redirected the request; redirects are not followed",
            )
        }
        if (response.code !in 200..299) {
            throw ProviderException(
                SourceErrorKind.UNAVAILABLE,
                "Project Gutenberg returned HTTP ${response.code}",
            )
        }
        return response.body
    }

    private suspend fun paceRequests() {
        requestPace.withLock {
            val now = System.nanoTime()
            val intervalNanos = minimumRequestIntervalMillis * NANOS_PER_MILLISECOND
            val remaining = intervalNanos - (now - lastRequestAtNanos)
            if (lastRequestAtNanos != 0L && remaining > 0L) {
                delay(remaining / NANOS_PER_MILLISECOND)
            }
            lastRequestAtNanos = System.nanoTime()
        }
    }

    private fun parseAtom(body: String): Element {
        try {
            val factory =
                DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = true
                    isXIncludeAware = false
                    isExpandEntityReferences = false
                    setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
                    setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                    setFeature("http://xml.org/sax/features/external-general-entities", false)
                    setFeature("http://xml.org/sax/features/external-parameter-entities", false)
                    setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "")
                    setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "")
                }
            val builder =
                factory.newDocumentBuilder().apply {
                    setEntityResolver { _, _ ->
                        throw IllegalArgumentException("External XML entities are disabled")
                    }
                }
            val root = builder.parse(InputSource(StringReader(body))).documentElement
            if (root.namespaceURI != ATOM_NS || root.localName != "feed") {
                throw ProviderException(
                    SourceErrorKind.INVALID_RESPONSE,
                    "Response is not an Atom OPDS feed",
                )
            }
            return root
        } catch (error: ProviderException) {
            throw error
        } catch (error: Exception) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg returned invalid or unsafe OPDS XML",
            )
        }
    }

    private fun typeMatchesFormat(type: String, href: String, format: EditionFormat): Boolean =
        when (format) {
            EditionFormat.EPUB ->
                type == "application/epub+zip" &&
                    (href.endsWith(".epub", true) ||
                        Regex("\\.epub\\.[a-z0-9.-]+$", RegexOption.IGNORE_CASE)
                            .containsMatchIn(href))
            EditionFormat.AZW3 ->
                type == "application/vnd.amazon.ebook" && href.endsWith(".azw3", true)
            else -> false
        }

    private fun Element.directElements(localName: String): List<Element> {
        val result = mutableListOf<Element>()
        for (index in 0 until childNodes.length) {
            val child = childNodes.item(index)
            if (child is Element && child.namespaceURI == ATOM_NS && child.localName == localName) {
                result += child
            }
        }
        return result
    }

    private fun Element.directElement(localName: String): Element? =
        directElements(localName).firstOrNull()

    private fun safeOfficialUri(reference: String, base: URI): URI {
        val uri =
            try {
                base.resolve(reference).normalize()
            } catch (_: Exception) {
                throw ProviderException(
                    SourceErrorKind.INVALID_RESPONSE,
                    "Project Gutenberg returned an invalid link",
                )
            }
        if (!isOfficialGutenbergUri(uri)) {
            throw ProviderException(
                SourceErrorKind.INVALID_RESPONSE,
                "Project Gutenberg link points outside its official HTTPS host",
            )
        }
        return uri
    }

    private fun isOfficialGutenbergUri(uri: URI): Boolean =
        uri.scheme.equals("https", true) &&
            uri.host.equals("www.gutenberg.org", true) &&
            uri.userInfo == null &&
            (uri.port == -1 || uri.port == 443) &&
            uri.fragment == null

    companion object {
        private const val ATOM_NS = "http://www.w3.org/2005/Atom"
        private const val ACQUISITION_REL = "http://opds-spec.org/acquisition"
        private const val SUBSECTION_REL = "subsection"
        private const val SEARCH_URI = "https://www.gutenberg.org/ebooks/search.opds/"
        private const val ORIGIN = "https://www.gutenberg.org"
        private const val USER_AGENT = "Burrow/0.1 (+https://github.com/vishnunathasuresh/burrow)"
        private const val RESPONSE_LIMIT_BYTES = 2 * 1024 * 1024
        private const val NANOS_PER_MILLISECOND = 1_000_000L

        private fun defaultClient() =
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .retryOnConnectionFailure(false)
                .callTimeout(java.time.Duration.ofSeconds(20))
                .build()
    }
}

internal data class AcquisitionLink(val uri: URI, val length: Long?, val rights: String)
