package no.novari.hmsreg.gateway

import no.novari.flyt.gateway.instance.HistoryClient
import no.novari.flyt.security.SourceApplication
import no.novari.hmsreg.gateway.models.CaseStatus
import org.springframework.stereotype.Service

@Service
class CaseStatusService(
    private val historyClient: HistoryClient,
) {
    fun getCaseStatus(sourceApplicationInstanceId: String): CaseStatus? =
        historyClient
            .getArchiveInstanceId(SourceApplication.HMSREG.id, sourceApplicationInstanceId)
            ?.let { CaseStatus(archiveCaseId = it) }
}
