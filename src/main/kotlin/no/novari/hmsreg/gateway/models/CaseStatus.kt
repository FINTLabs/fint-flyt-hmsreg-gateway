package no.novari.hmsreg.gateway.models

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "Status for a source application instance.")
data class CaseStatus(
    @field:Schema(description = "Archive case id for the Flyt case.", example = "2026/456")
    val archiveCaseId: String,
)
