package de.titus.simplyfile.e2e;

import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Path;

/**
 * Starts the whole application on a random port for the scenarios, backed by an
 * in-memory database, a temporary storage directory and {@link FakeAuth0} for the login.
 */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("e2e")
public class CucumberSpringConfiguration {

    static final Path STORAGE = TempDirectories.create("simplyfile-e2e-storage");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("storage.path", STORAGE::toString);
        // Only there to satisfy the Okta starter, nothing ever connects to it
        registry.add("okta.oauth2.issuer", () -> "https://auth0.invalid/");
        registry.add("okta.oauth2.client-id", () -> "unused");
        registry.add("okta.oauth2.client-secret", () -> "unused");
    }

    @TestConfiguration
    static class FakeLogin {

        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            return new InMemoryClientRegistrationRepository(FakeAuth0.clientRegistration());
        }

        // Without it the starter would ask the issuer for its keys on startup
        @Bean
        JwtDecoder jwtDecoder() {
            return token -> {
                throw new BadJwtException("The scenarios do not use bearer tokens");
            };
        }
    }
}
