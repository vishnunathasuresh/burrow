package app.burrow.data.providers

import app.burrow.core.model.AcquisitionError
import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.EditionFormat
import app.burrow.core.model.SourceErrorKind
import app.burrow.core.model.SourceSearchResult
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request

internal data class BoundedHttpResponse(
    val code: Int,
    val headers: okhttp3.Headers,
    val body: String,
)

internal suspend fun executeBounded(
    client: OkHttpClient,
    request: Request,
    limit: Int,
): BoundedHttpResponse = suspendCancellableCoroutine { continuation ->
    val call = client.newCall(request)
    continuation.invokeOnCancellation { call.cancel() }
    call.enqueue(
        object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) {
                if (continuation.isActive) continuation.resumeWithException(e)
            }

            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                try {
                    val result =
                        response.use {
                            BoundedHttpResponse(
                                it.code,
                                it.headers,
                                readBounded(it.body.byteStream(), limit),
                            )
                        }
                    if (continuation.isActive) continuation.resume(result)
                } catch (e: Exception) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            }
        }
    )
}

interface AcquisitionProvider {
    val info: AcquisitionSourceInfo

    suspend fun search(query: AcquisitionQuery): List<EditionCandidate>
}

/** A source may defer link discovery until the user selects a specific edition and format. */
interface AcquisitionLinkResolver {
    suspend fun resolve(candidate: EditionCandidate, format: EditionFormat): EditionCandidate
}

/** Concurrent bounded fan-out: each provider failure becomes a row-level result. */
class AcquisitionEngine(
    providers: List<AcquisitionProvider>,
    private val maxParallel: Int = 3,
    private val perProviderTimeoutMillis: Long = 15_000,
) {
    private val providers = providers.toList()

    init {
        require(maxParallel in 1..8)
        require(perProviderTimeoutMillis in 100..120_000)
    }

    fun searchIncremental(query: AcquisitionQuery): Flow<SourceSearchResult> = channelFlow {
        val semaphore = Semaphore(maxParallel)
        providers
            .filter { it.info.status != app.burrow.core.model.SourceStatus.DISABLED }
            .forEach { provider ->
                launch(kotlinx.coroutines.Dispatchers.Default) {
                    semaphore.withPermit {
                        val result =
                            try {
                                withTimeout(perProviderTimeoutMillis) {
                                    SourceSearchResult(
                                        provider.info.id,
                                        provider.search(query).take(100),
                                    )
                                }
                            } catch (timeout: TimeoutCancellationException) {
                                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                SourceSearchResult(
                                    provider.info.id,
                                    error =
                                        AcquisitionError(
                                            provider.info.id,
                                            SourceErrorKind.TIMEOUT,
                                            "Source request timed out",
                                        ),
                                )
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (t: Exception) {
                                SourceSearchResult(
                                    provider.info.id,
                                    error =
                                        AcquisitionError(
                                            provider.info.id,
                                            classify(t),
                                            "Source request failed",
                                        ),
                                )
                            }
                        send(result)
                    }
                }
            }
    }

    suspend fun search(query: AcquisitionQuery): List<SourceSearchResult> =
        searchIncremental(query).toList()

    suspend fun resolve(candidate: EditionCandidate, format: EditionFormat): EditionCandidate {
        val provider =
            providers.firstOrNull { it.info.id == candidate.sourceId }
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "Edition source is not enabled",
                )
        val resolver =
            provider as? AcquisitionLinkResolver
                ?: throw ProviderException(
                    SourceErrorKind.UNSUPPORTED,
                    "Source does not resolve download links",
                )
        return resolver.resolve(candidate, format)
    }

    private fun classify(t: Throwable) =
        when (t) {
            is ProviderException -> t.kind
            is IOException -> SourceErrorKind.UNAVAILABLE
            else -> SourceErrorKind.INVALID_RESPONSE
        }
}

class ProviderException(val kind: SourceErrorKind, message: String) : IOException(message)
