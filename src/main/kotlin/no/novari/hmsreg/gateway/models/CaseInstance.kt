package no.novari.hmsreg.gateway.models

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import no.novari.hmsreg.gateway.validation.ExactlyOneMainDocument
import tools.jackson.databind.annotation.JsonDeserialize
import java.time.LocalDateTime

@Schema(description = "HMSREG case with documents that is mapped to a Flyt instance.")
data class CaseInstance(
    @field:Schema(description = "Organization name.", example = "Eksempel Bygg AS")
    @field:NotBlank val organizationName: String,
    @field:Schema(
        description = "HMSREG instance id. Used as source application instance id in Flyt.",
        example = "12345",
    )
    @field:NotBlank val instanceId: String,
    @field:Schema(description = "Organization number.", example = "999999999")
    @field:NotBlank val organizationNumber: String,
    @field:Schema(description = "Project name.", example = "Ny skole")
    @field:NotBlank val projectName: String,
    @field:Schema(description = "Main supplier.", example = "Eksempel Entreprenør AS")
    @field:NotBlank val mainSupplier: String,
    @field:Schema(
        description =
            "When the case was processed: `yyyy-MM-ddTHH:mm:ss`, optionally with 7 fraction digits or a space " +
                "instead of `T`.",
        example = "2026-12-09T10:15:00",
        type = "string",
    )
    @field:JsonDeserialize(using = ProcessedDateTimeDeserializer::class)
    val processed: LocalDateTime,
    @field:Schema(description = "Email of the person who processed the case.", example = "saksbehandler@example.no")
    @field:NotBlank val processedByEmail: String,
    @field:Schema(description = "Status.", example = "Closed")
    @field:NotBlank val status: String,
    @field:Schema(description = "Type.", example = "Avvik")
    @field:NotBlank val type: String,
    @field:Schema(description = "Template.", example = "Standard")
    @field:NotBlank val template: String,
    @field:Schema(description = "Deviation code.", example = "A1")
    @field:NotBlank val deviationCode: String,
    @field:Schema(description = "Follow-up deviation code. Must be present, may be empty.")
    val deviationCodeFU: String,
    @field:Schema(description = "Project id.", example = "P-100")
    @field:NotBlank val projectId: String,
    @field:Schema(description = "Department.", example = "Eiendom")
    @field:NotBlank val department: String,
    @field:Schema(description = "Documents. Exactly one must have `isMainDocument: true`.")
    @field:NotEmpty
    @field:ExactlyOneMainDocument
    val documents: List<@Valid Document>,
) {
    companion object {
        const val PROCESSED_DATE_TIME_PATTERN_WITH_FRACTION = "yyyy-MM-dd'T'HH:mm:ss.SSSSSSS"
        const val PROCESSED_DATE_TIME_PATTERN_WITHOUT_FRACTION = "yyyy-MM-dd'T'HH:mm:ss"
        const val PROCESSED_DATE_TIME_PATTERN_WITH_SPACE_AND_FRACTION = "yyyy-MM-dd HH:mm:ss.SSSSSSS"
        const val PROCESSED_DATE_TIME_PATTERN_WITH_SPACE = "yyyy-MM-dd HH:mm:ss"
        const val PROCESSED_DATE_TIME_OUTPUT_PATTERN = PROCESSED_DATE_TIME_PATTERN_WITHOUT_FRACTION
    }
}
