package app.burrow.core.model

/** Versioned, Android-free contract for finding editions and acquiring user-authorized files. */
object AcquisitionContract {
    const val VERSION: Int = 1
}

enum class SourceCapability {
    SEARCH,
    DETAILS,
    RESOLVE,
    DOWNLOAD,
    AUDIOBOOKS,
    EXPERIMENTAL,
}

enum class SourceStatus {
    AVAILABLE,
    DISABLED,
    EXPERIMENTAL,
    AUTH_REQUIRED,
    CHALLENGE,
    UNAVAILABLE,
}

enum class SourceErrorKind {
    AUTH_REQUIRED,
    CHALLENGE,
    UNSUPPORTED,
    UNAVAILABLE,
    INVALID_RESPONSE,
    TOO_LARGE,
    IO,
    TIMEOUT,
}

enum class EditionFormat {
    EPUB,
    PDF,
    AZW3,
    M4B,
    MP3,
    UNKNOWN,
}

enum class MatchConfidence {
    EXACT_IDENTIFIER,
    HIGH,
    MEDIUM,
    LOW,
}

data class AcquisitionSourceInfo(
    val id: String,
    val name: String,
    val capabilities: Set<SourceCapability>,
    val status: SourceStatus,
    val statusMessage: String? = null,
)

data class AcquisitionQuery(
    val title: String,
    val author: String? = null,
    val language: String? = null,
) {
    init {
        require(title.isNotBlank())
        require(title.length <= 300)
    }
}

data class EditionCandidate(
    val sourceId: String,
    val sourceWorkId: String,
    val title: String,
    val authors: List<String>,
    val format: EditionFormat,
    val language: String? = null,
    val narrator: String? = null,
    val sizeBytes: Long? = null,
    val matchConfidence: MatchConfidence,
    val matchedIdentifier: String? = null,
    val downloadUri: String? = null,
    val metadataUri: String? = null,
    val attribution: String? = null,
    val chapters: List<AudioChapter> = emptyList(),
    val providerOrigin: String? = null,
) {
    init {
        require(sizeBytes == null || sizeBytes >= 0)
        require(
            matchConfidence != MatchConfidence.EXACT_IDENTIFIER ||
                !matchedIdentifier.isNullOrBlank()
        )
    }
}

data class AudioChapter(val title: String, val startMillis: Long?, val uri: String? = null)

data class AcquisitionError(val sourceId: String, val kind: SourceErrorKind, val message: String)

data class SourceSearchResult(
    val sourceId: String,
    val candidates: List<EditionCandidate> = emptyList(),
    val error: AcquisitionError? = null,
)

data class AuthorizationProvenance(
    val statement: String,
    val confirmedAtEpochMillis: Long,
    val sourceId: String,
    val sourceWorkId: String,
    val resolvedDownloadUri: String,
    val providerOrigin: String? = null,
) {
    init {
        require(statement.isNotBlank())
        require(sourceId.isNotBlank())
        require(sourceWorkId.isNotBlank())
        require(resolvedDownloadUri.isNotBlank())
        require(confirmedAtEpochMillis > 0)
    }
}
