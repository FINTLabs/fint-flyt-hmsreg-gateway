package no.novari.hmsreg.gateway

import jakarta.servlet.http.HttpServletRequest
import no.novari.flyt.gateway.instance.error.GatewayExceptionHandler
import no.novari.hmsreg.gateway.models.CaseInstance
import org.slf4j.LoggerFactory
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.validation.FieldError
import org.springframework.validation.ObjectError
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.ServletWebRequest
import org.springframework.web.context.request.WebRequest
import tools.jackson.core.exc.StreamReadException
import tools.jackson.databind.DatabindException
import tools.jackson.databind.exc.InvalidFormatException
import tools.jackson.databind.exc.MismatchedInputException
import tools.jackson.module.kotlin.KotlinInvalidNullException
import java.time.LocalDateTime
import java.time.OffsetDateTime

/**
 * Norwegian `fieldErrors` for invalid HMSREG requests. Everything else, such as a 502 from file-service, is answered
 * by the starter's [GatewayExceptionHandler].
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice(assignableTypes = [InstanceController::class])
class ApiExceptionHandler : GatewayExceptionHandler() {
    private val log = LoggerFactory.getLogger(ApiExceptionHandler::class.java)

    override fun handleMethodArgumentNotValid(
        exception: MethodArgumentNotValidException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> =
        badRequest(
            request = request.servletRequest(),
            message = "Ugyldig forespørsel. Se fieldErrors for detaljer.",
            fieldErrors =
                exception.bindingResult.fieldErrors.map(::toFieldError) +
                    exception.bindingResult.globalErrors.map(::toFieldError),
            cause = exception,
        )

    override fun handleHttpMessageNotReadable(
        exception: HttpMessageNotReadableException,
        headers: HttpHeaders,
        status: HttpStatusCode,
        request: WebRequest,
    ): ResponseEntity<Any> =
        badRequest(
            request = request.servletRequest(),
            message = "Ugyldig forespørsel. Mangler påkrevde felter eller ugyldig JSON.",
            fieldErrors = listOf(toRequestBodyError(exception.cause)),
            cause = exception.mostSpecificCause,
        )

    private fun badRequest(
        request: HttpServletRequest,
        message: String,
        fieldErrors: List<ApiFieldError>,
        cause: Throwable,
    ): ResponseEntity<Any> {
        log
            .atWarn()
            .addKeyValue("httpStatus", HttpStatus.BAD_REQUEST.value())
            .addKeyValue("path", request.requestURI)
            .addKeyValue("errorType", cause.javaClass.simpleName)
            .addKeyValue("fieldErrors", fieldErrors)
            .log("Rejected HMSREG case request")

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body<Any>(
            ApiErrorResponse(
                timestamp = OffsetDateTime.now(),
                status = HttpStatus.BAD_REQUEST.value(),
                error = HttpStatus.BAD_REQUEST.reasonPhrase,
                message = message,
                path = request.requestURI,
                fieldErrors = fieldErrors,
            ),
        )
    }

    private fun WebRequest.servletRequest(): HttpServletRequest = (this as ServletWebRequest).request

    private fun toFieldError(error: FieldError): ApiFieldError =
        ApiFieldError(
            field = error.field,
            message =
                when (error.code) {
                    "NotBlank" -> "Feltet er påkrevd og kan ikke være tomt."
                    "NotEmpty" -> "Feltet må inneholde minst én verdi."
                    "NotNull" -> "Feltet er påkrevd."
                    "ValidBase64" -> "Feltet må være Base64-kodet."
                    "ExactlyOneMainDocument" -> "Det må være nøyaktig ett hoveddokument."
                    else -> error.defaultMessage ?: "Ugyldig verdi."
                },
        )

    private fun toFieldError(error: ObjectError): ApiFieldError =
        ApiFieldError(
            field = error.objectName,
            message =
                when (error.code) {
                    "ExactlyOneMainDocument" -> "Det må være nøyaktig ett hoveddokument."
                    else -> error.defaultMessage ?: "Ugyldig verdi."
                },
        )

    private fun toRequestBodyError(cause: Throwable?): ApiFieldError =
        when (cause) {
            is InvalidFormatException -> {
                invalidFormatError(cause)
            }

            is KotlinInvalidNullException -> {
                ApiFieldError(
                    field = jacksonPath(cause) ?: cause.kotlinPropertyName,
                    message = "Feltet er påkrevd og kan ikke være null.",
                )
            }

            is MismatchedInputException -> {
                ApiFieldError(
                    field = jacksonPath(cause) ?: "requestBody",
                    message = "Ugyldig datatype eller manglende påkrevd felt.",
                )
            }

            is StreamReadException -> {
                ApiFieldError(
                    field = "requestBody",
                    message = "Ugyldig JSON-syntaks.",
                )
            }

            is DatabindException -> {
                ApiFieldError(
                    field = jacksonPath(cause) ?: "requestBody",
                    message = "Ugyldig JSON-verdi.",
                )
            }

            else -> {
                ApiFieldError(
                    field = "requestBody",
                    message = "Ugyldig JSON eller datatype.",
                )
            }
        }

    private fun invalidFormatError(exception: InvalidFormatException): ApiFieldError {
        val field = jacksonPath(exception) ?: "requestBody"

        return ApiFieldError(
            field = field,
            message =
                when (exception.targetType) {
                    LocalDateTime::class.java -> {
                        "Ugyldig datoformat. Forventet format er " +
                            "${CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITH_FRACTION}, " +
                            "${CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITHOUT_FRACTION}, " +
                            "${CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITH_SPACE_AND_FRACTION} eller " +
                            "${CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITH_SPACE}, for eksempel " +
                            "2026-06-03T10:13:15.0000000 eller 2026-06-03 10:13:15."
                    }

                    MediaType::class.java -> {
                        "Ugyldig mediatype. Bruk for eksempel application/pdf."
                    }

                    else -> {
                        "Ugyldig verdi eller datatype."
                    }
                },
        )
    }

    private fun jacksonPath(exception: DatabindException): String? {
        if (exception.path.isEmpty()) {
            return null
        }

        return buildString {
            exception.path.forEach { reference ->
                val fieldName = reference.propertyName

                if (fieldName != null) {
                    if (isNotEmpty()) {
                        append(".")
                    }
                    append(fieldName)
                } else if (reference.index >= 0) {
                    append("[")
                    append(reference.index)
                    append("]")
                }
            }
        }.takeIf(String::isNotEmpty)
    }
}

data class ApiErrorResponse(
    val timestamp: OffsetDateTime,
    val status: Int,
    val error: String,
    val message: String,
    val path: String,
    val fieldErrors: List<ApiFieldError>,
)

data class ApiFieldError(
    val field: String,
    val message: String,
)
