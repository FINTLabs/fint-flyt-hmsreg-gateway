package no.novari.hmsreg.gateway

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Content
import io.swagger.v3.oas.annotations.responses.ApiResponse
import io.swagger.v3.oas.annotations.security.SecurityRequirement
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import no.novari.flyt.gateway.instance.InstanceProcessor
import no.novari.flyt.security.UrlPaths.EXTERNAL_API
import no.novari.hmsreg.gateway.models.CaseInstance
import no.novari.hmsreg.gateway.models.CaseStatus
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@Tag(name = "Instances", description = "Receive HMSREG cases and retrieve case status.")
@SecurityRequirement(name = OPEN_API_BEARER_AUTH_SCHEME)
@RestController
@RequestMapping("$EXTERNAL_API/hmsreg/instances/sak")
class InstanceController(
    private val caseInstanceProcessor: InstanceProcessor<CaseInstance>,
    private val caseStatusService: CaseStatusService,
) {
    @Operation(
        summary = "Get case status",
        description = "Returns the archive case id for an HMSREG case when a Flyt case exists.",
        responses = [
            ApiResponse(responseCode = "200", description = "Case status found."),
            ApiResponse(
                responseCode = "401",
                description = "Missing or invalid bearer token, or a token from another client.",
                content = [Content()],
            ),
            ApiResponse(
                responseCode = "404",
                description = "No archived case: the instance is unknown, still in progress, or failed.",
                content = [Content()],
            ),
            ApiResponse(responseCode = "500", description = "System error in the gateway.", content = [Content()]),
            ApiResponse(
                responseCode = "502",
                description = "Flyt could not look up the case. Try again later.",
                content = [Content()],
            ),
        ],
    )
    @GetMapping("{sourceApplicationInstanceId}/status")
    fun getCaseStatus(
        @Parameter(description = "The `instanceId` the case was sent with.", example = "t5n8w1")
        @PathVariable sourceApplicationInstanceId: String,
    ): ResponseEntity<CaseStatus> =
        caseStatusService
            .getCaseStatus(sourceApplicationInstanceId)
            ?.let { ResponseEntity.ok(it) }
            ?: throw ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Case with sourceApplicationInstanceId=$sourceApplicationInstanceId could not be found",
            )

    @Operation(
        summary = "Submit case",
        description = "Receives an HMSREG case with its documents and maps it to a Flyt instance.",
        responses = [
            ApiResponse(responseCode = "202", description = "Instance accepted for processing.", content = [Content()]),
            ApiResponse(
                responseCode = "400",
                description =
                    "Invalid instance payload, such as a missing field or a document that is not Base64. " +
                        "The fields are listed in `fieldErrors`.",
                content = [Content()],
            ),
            ApiResponse(
                responseCode = "401",
                description = "Missing or invalid bearer token, or a token from another client.",
                content = [Content()],
            ),
            ApiResponse(responseCode = "413", description = "Request or document is too large.", content = [Content()]),
            ApiResponse(
                responseCode = "422",
                description =
                    "Instance was rejected: an invalid media type, a document Flyt cannot store, or no active " +
                        "integration for it.",
                content = [Content()],
            ),
            ApiResponse(
                responseCode = "500",
                description = "System error in the gateway. Send the instance again later.",
                content = [Content()],
            ),
            ApiResponse(
                responseCode = "502",
                description = "Flyt could not store a document. Send the instance again later.",
                content = [Content()],
            ),
        ],
    )
    @PostMapping
    fun postIncomingInstanceWithCollectionElements(
        @Valid
        @RequestBody caseInstance: CaseInstance,
    ): ResponseEntity<Void> = caseInstanceProcessor.processInstance(caseInstance)
}
