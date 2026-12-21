package no.novari.hmsreg.gateway

import no.novari.flyt.gateway.instance.InstanceProcessor
import no.novari.hmsreg.gateway.models.CaseInstance
import org.assertj.core.api.Assertions.assertThat
import org.hamcrest.Matchers.containsString
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mockito.mock
import org.springframework.boot.test.system.CapturedOutput
import org.springframework.boot.test.system.OutputCaptureExtension
import org.springframework.http.MediaType
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean
import tools.jackson.module.kotlin.jsonMapper
import tools.jackson.module.kotlin.kotlinModule
import tools.jackson.module.kotlin.readValue
import java.time.LocalDateTime

@ExtendWith(OutputCaptureExtension::class)
class InstanceControllerValidationTest {
    private val validator =
        LocalValidatorFactoryBean().apply {
            afterPropertiesSet()
        }

    // Jackson 3 has java.time built in, and writes dates as ISO strings by default.
    private val objectMapper = jsonMapper { addModule(kotlinModule()) }

    @Suppress("UNCHECKED_CAST")
    private val caseInstanceProcessor = mock(InstanceProcessor::class.java) as InstanceProcessor<CaseInstance>
    private val caseStatusService = mock(CaseStatusService::class.java)

    private val mockMvc =
        MockMvcBuilders
            .standaloneSetup(InstanceController(caseInstanceProcessor, caseStatusService))
            .setControllerAdvice(ApiExceptionHandler())
            .setMessageConverters(JacksonJsonHttpMessageConverter(objectMapper))
            .setValidator(validator)
            .build()

    @Test
    fun `given processed with allowed date formats should deserialize`() {
        listOf(
            "2026-06-03T10:13:15.0000000",
            "2026-06-03T10:13:15",
            "2026-06-03 10:13:15.0000000",
            "2026-06-03 10:13:15",
        ).forEach { processed ->
            val caseInstance =
                objectMapper.readValue<CaseInstance>(validRequestBody(processed = processed))

            assertThat(caseInstance.processed).isEqualTo(LocalDateTime.parse("2026-06-03T10:13:15"))
        }
    }

    @Test
    fun `given processed with wrong date format should return and log field error`(output: CapturedOutput) {
        mockMvc
            .perform(
                post("/api/hmsreg/instances/sak")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequestBody(processed = "2026/06/03 10:13:15")),
            ).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.fieldErrors[0].field").value("processed"))
            .andExpect(
                jsonPath("$.fieldErrors[0].message")
                    .value(containsString(CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITH_FRACTION)),
            ).andExpect(
                jsonPath("$.fieldErrors[0].message")
                    .value(containsString(CaseInstance.PROCESSED_DATE_TIME_PATTERN_WITH_SPACE)),
            )

        assertThat(output.out)
            .contains(
                "\"httpStatus\":400",
                "\"errorType\":\"InvalidFormatException\"",
                "\"field\":\"processed\"",
                "Ugyldig datoformat",
            ).doesNotContain("2026/06/03 10:13:15", "SG92ZWRkb2t1bWVudA==")
    }

    @Test
    fun `given blank documentBase64 should return and log field error`(output: CapturedOutput) {
        mockMvc
            .perform(
                post("/api/hmsreg/instances/sak")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequestBody(documentBase64 = "")),
            ).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.fieldErrors[0].field").value("documents[0].documentBase64"))
            .andExpect(jsonPath("$.fieldErrors[0].message").value("Feltet er påkrevd og kan ikke være tomt."))

        assertThat(output.out)
            .contains("\"field\":\"documents[0].documentBase64\"", "Feltet er påkrevd og kan ikke være tomt.")
    }

    @Test
    fun `given documentBase64 that is not Base64 should return field error`() {
        mockMvc
            .perform(
                post("/api/hmsreg/instances/sak")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequestBody(documentBase64 = "ikke base64!")),
            ).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.fieldErrors[0].field").value("documents[0].documentBase64"))
            .andExpect(jsonPath("$.fieldErrors[0].message").value("Feltet må være Base64-kodet."))
    }

    @Test
    fun `given documentBase64 with line breaks should pass validation, like file-service`() {
        val caseInstance =
            objectMapper.readValue<CaseInstance>(
                validRequestBody(documentBase64 = "SG92\\r\\nZWRk\\r\\nb2t1\\r\\nbWVudA=="),
            )

        assertThat(caseInstance.documents.single().documentBase64).contains("\r\n")
        assertThat(validator.validate(caseInstance)).isEmpty()
    }

    @Test
    fun `given malformed JSON should return syntax error`() {
        mockMvc
            .perform(
                post("/api/hmsreg/instances/sak")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"organizationName\": "),
            ).andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.fieldErrors[0].field").value("requestBody"))
            .andExpect(jsonPath("$.fieldErrors[0].message").value("Ugyldig JSON-syntaks."))
    }

    @Test
    fun `given blank deviationCodeFU should pass validation`() {
        val caseInstance =
            objectMapper.readValue<CaseInstance>(validRequestBody(deviationCodeFU = ""))

        assertThat(validator.validate(caseInstance)).isEmpty()
    }

    private fun validRequestBody(
        processed: String = "2026-06-03T10:13:15.0000000",
        documentBase64: String = "SG92ZWRkb2t1bWVudA==",
        deviationCodeFU: String = "Ikke relevant",
    ): String =
        """
        {
          "organizationName": "TEST ORGANISASJON AS",
          "instanceId": "aa9d0046-982c-4e7f-b112-c34c25c2076f",
          "organizationNumber": "123456789",
          "projectName": "Testprosjekt",
          "mainSupplier": "TEST LEVERANDØR AS",
          "processed": "$processed",
          "processedByEmail": "test@example.org",
          "status": "Godkjent",
          "type": "Innregistrering",
          "template": "Ikke relevant",
          "deviationCode": "Ikke relevant",
          "deviationCodeFU": "$deviationCodeFU",
          "projectId": "TEST-1",
          "department": "Testavdeling",
          "documents": [
            {
              "documentBase64": "$documentBase64",
              "documentDatetime": "2026-06-05 08:11",
              "filename": "test-dokument.pdf",
              "title": "Testdokument",
              "mediatype": "application/pdf",
              "isMainDocument": true
            }
          ]
        }
        """.trimIndent()
}
