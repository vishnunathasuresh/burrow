package app.burrow.data.providers

import app.burrow.core.model.AcquisitionQuery
import app.burrow.core.model.AcquisitionSourceInfo
import app.burrow.core.model.EditionCandidate
import app.burrow.core.model.SourceCapability
import app.burrow.core.model.SourceErrorKind
import app.burrow.core.model.SourceStatus

/** Visible research target only; no endpoint or account workflow is claimed. */
class MobilismPendingProvider : AcquisitionProvider {
    override val info =
        AcquisitionSourceInfo(
            id = "mobilism",
            name = "Mobilism",
            capabilities = setOf(SourceCapability.SEARCH),
            status = SourceStatus.UNAVAILABLE,
            statusMessage =
                "Pending: no verified public search contract or authorized integration is available",
        )

    override suspend fun search(query: AcquisitionQuery): List<EditionCandidate> =
        throw ProviderException(
            SourceErrorKind.UNSUPPORTED,
            "Mobilism integration is pending verification",
        )
}
