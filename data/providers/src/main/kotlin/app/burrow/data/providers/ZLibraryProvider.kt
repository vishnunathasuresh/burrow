package app.burrow.data.providers

import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.EditionFormat
import app.burrow.core.model.MatchConfidence
import app.burrow.core.model.SourceCapability
import app.burrow.core.model.SourceErrorKind
import app.burrow.core.model.SourceStatus
import java.net.URI
import java.net.URLEncoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Unofficial EAPI adapter; explicit HTTPS origin only, no bundled domains, login flow or challenge
 * bypass.
 */
class ZLibraryEapiProvider(origin: String?) : AcquisitionProvider {
    private val client =
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    private val base: URI? = origin?.let(::URI)
    override val info: AcquisitionSourceInfo =
        AcquisitionSourceInfo(
            "zlibrary-eapi",
            "Z-Library (unofficial EAPI)",
            setOf(SourceCapability.SEARCH, SourceCapability.RESOLVE, SourceCapability.EXPERIMENTAL),
            if (base == null) SourceStatus.DISABLED else SourceStatus.EXPERIMENTAL,
            if (base == null) "Configure an explicit HTTPS origin to enable experimental search"
            else "Unofficial interface; access and authorization are unverified",
        )

    init {
        if (base != null) requireValidOrigin(base)
    }

    override suspend fun search(query: AcquisitionQuery): List<EditionCandidate> {
        val origin =
            base
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "No Z-Library origin configured",
                )
        val url = origin.resolve("/eapi/book/search")
        val form = "message=${URLEncoder.encode(query.title, "UTF-8")}&page=1&limit=50"
        val request =
            Request.Builder()
                .url(url.toString())
                .post(form.toRequestBody("application/x-www-form-urlencoded".toMediaType()))
                .header("Accept", "application/json")
                .header("source", "android")
                .build()
        val response = executeBounded(client, request, 2 * 1024 * 1024)
        if (response.code in 300..399)
            throw ProviderException(
                SourceErrorKind.UNAVAILABLE,
                "Origin redirected; verify it explicitly before continuing",
            )
        val body = response.body
        if (response.code == 401 || response.code == 403) {
            val challenge =
                response.headers["Content-Type"].orEmpty().contains("text/html", true) ||
                    body.contains("captcha", true) ||
                    body.contains("cloudflare", true)
            throw ProviderException(
                if (challenge) SourceErrorKind.CHALLENGE else SourceErrorKind.AUTH_REQUIRED,
                if (challenge) "Configured origin presented an access challenge"
                else "Configured origin denied access; no authentication is configured",
            )
        }
        if (response.code !in 200..299)
            throw ProviderException(
                SourceErrorKind.UNAVAILABLE,
                "Configured origin returned HTTP ${response.code}",
            )
        return parseSearch(body)
    }

    internal fun parseSearch(body: String): List<EditionCandidate> {
        val origin = requireNotNull(base)
        val root = Json.parseToJsonElement(body).jsonObject
        if (root["success"]?.jsonPrimitive?.content != "1") {
            val msg = root["error"]?.jsonPrimitive?.content.orEmpty()
            val kind =
                when {
                    msg.contains("challenge", true) ||
                        msg.contains("captcha", true) ||
                        msg.contains("cloudflare", true) -> SourceErrorKind.CHALLENGE
                    msg.contains("authoriz", true) ||
                        msg.contains("login", true) ||
                        msg.contains("credential", true) -> SourceErrorKind.AUTH_REQUIRED
                    else -> SourceErrorKind.UNAVAILABLE
                }
            throw ProviderException(
                kind,
                when (kind) {
                    SourceErrorKind.CHALLENGE -> "Origin presented an access challenge"
                    SourceErrorKind.AUTH_REQUIRED ->
                        "Origin requires an account session; no credentials are configured"
                    else -> "Origin rejected search"
                },
            )
        }
        return root["books"]
            ?.jsonArray
            ?.mapNotNull { node ->
                val book = node.jsonObject
                val id = book["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val title = book["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val ext = book["extension"]?.jsonPrimitive?.content?.lowercase()
                val format =
                    when (ext) {
                        "epub" -> EditionFormat.EPUB
                        "pdf" -> EditionFormat.PDF
                        "azw3",
                        "mobi" -> if (ext == "azw3") EditionFormat.AZW3 else EditionFormat.UNKNOWN
                        else -> EditionFormat.UNKNOWN
                    }
                val size =
                    book["filesize"]?.jsonPrimitive?.content?.toLongOrNull()?.takeIf { it >= 0 }
                val hash = book["hash"]?.jsonPrimitive?.content
                EditionCandidate(
                    info.id,
                    if (hash == null) id else "$id:$hash",
                    title,
                    book["author"]?.jsonPrimitive?.content?.let(::listOf).orEmpty(),
                    format,
                    language = book["language"]?.jsonPrimitive?.content,
                    sizeBytes = size,
                    matchConfidence = MatchConfidence.LOW,
                    downloadUri = null,
                    metadataUri = book["href"]?.jsonPrimitive?.content,
                    attribution = "Unofficial EAPI origin ${origin.host}",
                    providerOrigin = origin.canonicalOrigin(),
                )
            }
            .orEmpty()
    }

    /**
     * Resolve the provider's link endpoint only after the edition is selected. This is not a file
     * URL yet.
     */
    suspend fun resolveDownload(candidate: EditionCandidate): EditionCandidate {
        val origin =
            base
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "No Z-Library origin configured",
                )
        require(
            candidate.sourceId == info.id && candidate.providerOrigin == origin.canonicalOrigin()
        ) {
            "Edition belongs to another provider origin"
        }
        val (id, hash) =
            candidate.sourceWorkId.split(':', limit = 2).takeIf { it.size == 2 }
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "Edition is missing its EAPI hash",
                )
        require(
            id.matches(Regex("[A-Za-z0-9_-]{1,128}")) && hash.matches(Regex("[A-Za-z0-9_-]{1,128}"))
        )
        val endpoint = origin.resolve("/eapi/book/$id/$hash/file")
        val request =
            Request.Builder()
                .url(endpoint.toString())
                .header("Accept", "application/json")
                .header("source", "android")
                .build()
        val response = executeBounded(client, request, 2 * 1024 * 1024)
        if (response.code !in 200..299)
            throw ProviderException(
                if (response.code == 401 || response.code == 403) SourceErrorKind.AUTH_REQUIRED
                else SourceErrorKind.UNAVAILABLE,
                "Configured origin denied file-link resolution",
            )
        val resolved = resolveEapiFileUrl(response.body, origin)
        require(resolved.scheme == "https" && resolved.host != null && resolved.userInfo == null) {
            "Resolved file link must use HTTPS without embedded credentials"
        }
        return candidate.copy(downloadUri = resolved.toString())
    }

    private fun requireValidOrigin(uri: URI) {
        require(
            uri.scheme == "https" &&
                uri.host != null &&
                uri.userInfo == null &&
                uri.query == null &&
                uri.fragment == null &&
                uri.path in listOf("", "/")
        ) {
            "Origin must be a bare HTTPS host without credentials, path, query, or fragment"
        }
        require(!uri.host.matches(Regex("\\d{1,3}(\\.\\d{1,3}){3}")) && !uri.host.contains(':')) {
            "IP literal origins require separate verification"
        }
    }
}

internal fun resolveEapiFileUrl(jsonBody: String, origin: URI): URI {
    val root = Json.parseToJsonElement(jsonBody).jsonObject
    if (root["success"]?.jsonPrimitive?.content != "1")
        throw ProviderException(SourceErrorKind.UNAVAILABLE, "Origin rejected file-link resolution")
    val nested = root["file"] as? kotlinx.serialization.json.JsonObject
    val raw =
        nested?.get("downloadLink")?.jsonPrimitive?.content
            ?: root["downloadLink"]?.jsonPrimitive?.content
            ?: root["url"]?.jsonPrimitive?.content
            ?: root["link"]?.jsonPrimitive?.content
            ?: throw ProviderException(
                SourceErrorKind.UNSUPPORTED,
                "Origin response did not include a downloadable file link",
            )
    val resolved = origin.resolve(raw)
    if (
        resolved.scheme != "https" ||
            resolved.host == null ||
            resolved.userInfo != null ||
            resolved.fragment != null
    ) {
        throw ProviderException(
            SourceErrorKind.INVALID_RESPONSE,
            "Origin returned an unsafe file-link target",
        )
    }
    return resolved
}

internal fun readBounded(input: java.io.InputStream, limit: Int): String {
    val bytes = input.use { it.readAtMost(limit + 1) }
    if (bytes.size > limit)
        throw ProviderException(
            SourceErrorKind.TOO_LARGE,
            "Provider response exceeds the 2 MiB limit",
        )
    return bytes.toString(Charsets.UTF_8)
}

internal fun URI.canonicalOrigin(): String =
    URI(scheme.lowercase(), null, host.lowercase(), if (port == 443) -1 else port, null, null, null)
        .toASCIIString()
