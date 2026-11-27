package edu.rutmiit.enterprise.exhibition;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.web.client.RestClient;

import com.sun.net.httpserver.HttpServer;

import edu.rutmiit.enterprise.exhibition.config.ResilienceSettings;
import edu.rutmiit.enterprise.exhibition.config.ReviewSettings;
import edu.rutmiit.enterprise.exhibition.service.ReviewClient;
import edu.rutmiit.enterprise.exhibition.service.ReviewProtection;
import edu.rutmiit.enterprise.exhibition.service.ReviewRetry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

public class ReviewPayloadTest {
    @Test
    void originalTwoFieldReviewPayloadIsReadable() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/reviews/", exchange -> {
            byte[] body = "{\"petId\":\"22222222-2222-4222-8222-222222222222\",\"likesCount\":14,\"comments\":[\"Such a cutie!\"]}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var registry = new SimpleMeterRegistry();
            var settings = new ReviewSettings("http://127.0.0.1:" + server.getAddress().getPort(),
                    Duration.ofMillis(200), Duration.ofMillis(800), Duration.ofMillis(2600),
                    Duration.ofMillis(100), 2, Duration.ZERO, Duration.ofSeconds(1), 0.5);
            var guard = new ReviewProtection(new ReviewRetry(settings, registry),
                    new ResilienceSettings(10, 5, 50, Duration.ofSeconds(10), 2, 4, 100, Duration.ofSeconds(1)), registry);
            var clients = mock(OAuth2AuthorizedClientManager.class);
            var registration = ClientRegistration.withRegistrationId("review").clientId("test")
                    .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS).tokenUri("http://localhost/token").build();
            var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "test-token",
                    Instant.now(), Instant.now().plusSeconds(60));
            when(clients.authorize(any())).thenReturn(new OAuth2AuthorizedClient(registration, "exhibition-service", token));
            var client = new ReviewClient(RestClient.create(settings.baseUrl()), guard, clients);
            var body = client.review(UUID.fromString("22222222-2222-4222-8222-222222222222"));
            assertThat(body).isNotNull();
            assertThat(body.likesCount()).isEqualTo(14);
            assertThat(body.comments()).containsExactly("Such a cutie!");
            assertThat(body.degraded()).isFalse();
        } finally { server.stop(0); }
    }
}