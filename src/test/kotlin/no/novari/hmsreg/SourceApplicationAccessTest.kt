package no.novari.hmsreg

import no.novari.hmsreg.gateway.CaseStatusService
import no.novari.hmsreg.gateway.models.CaseStatus
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant

/**
 * Starts the app with its own security configuration. Only the token decoding is mocked, so flyt-security-starter's
 * check of the HMSREG client runs as in production, behind the context path the overlays set.
 */
@SpringBootTest(
    properties = [
        "fint.org-id=fintlabs.no",
        "novari.kafka.topic.org-id=fintlabs-no",
        "spring.kafka.admin.auto-create=false",
        "fint.flyt.authorization.sso.client-id=internal-client",
        "fint.flyt.authorization.sso.client-secret=test",
        "fint.sso.client-id=file-client",
        "fint.sso.client-secret=test",
        "fint.flyt.hmsreg.sso.client-id=$HMSREG_CLIENT",
        "server.servlet.context-path=$CONTEXT_PATH",
    ],
)
@AutoConfigureMockMvc
class SourceApplicationAccessTest {
    @Autowired
    private lateinit var mvc: MockMvc

    @MockitoBean
    private lateinit var jwtDecoder: JwtDecoder

    @MockitoBean
    private lateinit var caseStatusService: CaseStatusService

    @ParameterizedTest
    @CsvSource("$HMSREG_CLIENT, 200", "internal-client, 401", "another-client, 401")
    fun `only the HMSREG client reaches the HMSREG routes`(
        client: String,
        expectedStatus: Int,
    ) {
        whenever(caseStatusService.getCaseStatus("instance-1")).thenReturn(CaseStatus("2026/1"))
        // NAM sets aud to the client that asked for a client_credentials token.
        whenever(jwtDecoder.decode(any())).thenReturn(
            Jwt
                .withTokenValue("token")
                .header("alg", "none")
                .subject(client)
                .audience(listOf(client))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build(),
        )

        mvc
            .perform(
                get("$CONTEXT_PATH/api/hmsreg/instances/sak/instance-1/status")
                    .contextPath(CONTEXT_PATH)
                    .header("Authorization", "Bearer token"),
            ).andExpect(status().`is`(expectedStatus))
    }
}

private const val HMSREG_CLIENT = "hmsreg-client"
private const val CONTEXT_PATH = "/fintlabs-no"
