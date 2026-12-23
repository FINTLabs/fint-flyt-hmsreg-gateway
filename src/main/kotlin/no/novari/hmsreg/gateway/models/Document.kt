package no.novari.hmsreg.gateway.models

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import no.novari.flyt.gateway.instance.validation.constraints.ValidBase64
import org.springframework.http.MediaType

@Schema(description = "Document with Base64 content.")
data class Document(
    @field:Schema(description = "File name.", example = "avvik.pdf")
    @field:NotBlank val filename: String,
    @field:Schema(description = "Whether this is the main document.", example = "true")
    val isMainDocument: Boolean,
    @field:Schema(description = "Document title.", example = "Avviksrapport")
    @field:NotBlank val title: String,
    @field:Schema(description = "Document date and time.", example = "2026-12-09T10:15:00")
    @field:NotBlank val documentDatetime: String,
    @field:Schema(description = "Media type of the file.", example = "application/pdf", type = "string")
    @field:NotNull val mediatype: MediaType,
    @field:Schema(description = "File content, Base64-encoded.", example = "JVBERi0xLjQK")
    @field:NotBlank
    @field:ValidBase64 val documentBase64: String,
)
