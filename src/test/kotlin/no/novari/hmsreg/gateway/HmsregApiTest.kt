package no.novari.hmsreg.gateway

import no.novari.flyt.gateway.instance.FileClient
import no.novari.flyt.gateway.instance.InstanceProcessorFactoryService
import no.novari.flyt.gateway.instance.IntgrConfClient
import no.novari.flyt.gateway.instance.error.GlobalExceptionHandler
import no.novari.flyt.gateway.instance.kafka.InstanceErrorEventProducerService
import no.novari.flyt.gateway.instance.kafka.ReceivedInstanceEventProducerService
import no.novari.flyt.gateway.instance.model.Integration
import no.novari.flyt.gateway.instance.validation.InstanceValidationService
import no.novari.flyt.security.FlytSecurityProperties
import no.novari.flyt.security.SourceApplication
import no.novari.hmsreg.gateway.mapping.CaseInstanceMappingService
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.springframework.http.MediaType
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter
import org.springframework.test.web.client.ExpectedCount
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders.standaloneSetup
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean
import org.springframework.web.client.RestClient
import tools.jackson.module.kotlin.jsonMapper
import tools.jackson.module.kotlin.kotlinModule

/** The real processor and FileClient behind the controller, with the gateway's advice and the starter's. */
class HmsregApiTest {
    private val validator = LocalValidatorFactoryBean().apply { afterPropertiesSet() }
    private val fileBuilder = RestClient.builder()
    private val files = MockRestServiceServer.bindTo(fileBuilder).build()
    private val receivedInstanceEventProducerService = mock<ReceivedInstanceEventProducerService>()
    private val intgrConfClient =
        mock<IntgrConfClient> {
            on { getIntegration(any()) } doReturn
                Integration(
                    id = 1L,
                    sourceApplicationId = SourceApplication.HMSREG.id,
                    sourceApplicationIntegrationId = "sak",
                    destination = "arkiv",
                    state = Integration.State.ACTIVE,
                    activeConfigurationId = 2L,
                )
        }

    private val processor =
        CaseInstanceProcessorConfiguration().caseInstanceProcessor(
            InstanceProcessorFactoryService(
                intgrConfClient,
                InstanceValidationService(validator),
                receivedInstanceEventProducerService,
                mock<InstanceErrorEventProducerService>(),
                FlytSecurityProperties(
                    external =
                        FlytSecurityProperties.External(
                            paths = listOf("/api/hmsreg/instances/**"),
                            sourceApplication = SourceApplication.HMSREG,
                        ),
                ),
                FileClient(fileBuilder.build(), "http://file-service"),
            ),
            CaseInstanceMappingService(),
        )
    private val mvc =
        standaloneSetup(InstanceController(processor, mock()))
            .setControllerAdvice(ApiExceptionHandler(), GlobalExceptionHandler())
            .setMessageConverters(JacksonJsonHttpMessageConverter(jsonMapper { addModule(kotlinModule()) }))
            .setValidator(validator)
            .build()

    @AfterEach
    fun closeValidator() = validator.close()

    @Test
    fun `invalid JSON keeps the Norwegian fieldErrors`() {
        mvc
            .perform(post(CASES).contentType(MediaType.APPLICATION_JSON).content("{\"organizationName\": "))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.fieldErrors[0].field").value("requestBody"))
            .andExpect(jsonPath("$.fieldErrors[0].message").value("Ugyldig JSON-syntaks."))
    }

    @Test
    fun `a file id file-service sends that cannot be read gives 502, not 400`() {
        // FileClient tries 5 times, with 15 seconds of backoff in all.
        files
            .expect(ExpectedCount.times(5), requestTo("http://file-service/api/intern-klient/filer"))
            .andRespond(withSuccess("\"not-a-file-id\"", MediaType.APPLICATION_JSON))

        mvc
            .perform(post(CASES).contentType(MediaType.APPLICATION_JSON).content(validRequestBody()))
            .andExpect(status().isBadGateway)
            .andExpect(jsonPath("$.status").value(502))
            .andExpect(jsonPath("$.fieldErrors").doesNotExist())

        files.verify()
        verify(receivedInstanceEventProducerService, never()).publish(any(), any())
    }

    private companion object {
        const val CASES = "/api/hmsreg/instances/sak"
    }
}
