package edu.rutmiit.enterprise.exhibition;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"management.server.port=0", "app.outbox.enabled=false"})
@ActiveProfiles("session-auth")
@Testcontainers(disabledWithoutDocker = true)
class SessionHttpTest {
    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:17.6-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @LocalServerPort
    int port;

    @Test
    void loginRequiresCsrfAndWrongPasswordDoesNotAuthenticate() throws Exception {
        Browser browser = new Browser();
        assertThat(browser.post("/login", "username=admin&password=admin",
                "application/x-www-form-urlencoded", null).statusCode()).isEqualTo(403);
        var page = browser.get("/login");
        var match = Pattern.compile("name=\"_csrf\" type=\"hidden\" value=\"([^\"]+)\"")
                .matcher(page.body());
        assertThat(match.find()).isTrue();
        var failed = browser.post("/login", "username=admin&password=wrong&_csrf="
                + URLEncoder.encode(match.group(1), StandardCharsets.UTF_8),
                "application/x-www-form-urlencoded", null);
        assertThat(failed.statusCode()).isEqualTo(302);
        assertThat(failed.headers().firstValue("location").orElseThrow()).endsWith("/login?error");
        assertThat(browser.get("/api/pets").statusCode()).isEqualTo(302);
    }

    @Test
    void csrfBelongsToItsSessionAndLogoutCannotBeForged() throws Exception {
        Browser admin = new Browser();
        admin.login("admin");
        Browser visitor = new Browser();
        visitor.login("visitor");
        assertThat(admin.post("/api/owners", "{\"name\":\"Other session token\", \"age\": 40}",
                "application/json", visitor.token()).statusCode()).isEqualTo(403);
        assertThat(admin.post("/logout", "", "application/x-www-form-urlencoded", null)
                .statusCode()).isEqualTo(403);
        assertThat(admin.get("/api/pets").statusCode()).isEqualTo(200);
        assertThat(admin.post("/logout", "", "application/x-www-form-urlencoded", admin.token())
                .statusCode()).isEqualTo(302);
        visitor.post("/logout", "", "application/x-www-form-urlencoded", visitor.token());
    }

    @Test
    void lessonRequestsEnforceAuthenticationCsrfRolesAndLogout() throws Exception {
        Browser admin = new Browser();
        var anonymous = admin.get("/api/pets");
        assertThat(anonymous.statusCode()).isEqualTo(302);
        assertThat(anonymous.headers().firstValue("location").orElseThrow()).endsWith("/login");
        admin.login("admin");
        assertThat(admin.get("/api/pets").statusCode()).isEqualTo(200);
        String adminToken = admin.token();
        assertThat(admin.post("/api/owners", "{\"name\":\"HTTP Test Owner\", \"age\": 40}",
                "application/json", adminToken).statusCode()).isEqualTo(201);
        assertThat(admin.post("/api/owners", "{\"name\":\"Missing CSRF\", \"age\": 40}",
                "application/json", null).statusCode()).isEqualTo(403);
        assertThat(admin.post("/api/owners", "{\"name\":\"Wrong CSRF\", \"age\": 40}",
                "application/json", "incorrect-token").statusCode()).isEqualTo(403);

        Browser visitor = new Browser();
        visitor.login("visitor");
        assertThat(visitor.get("/api/pets").statusCode()).isEqualTo(200);
        assertThat(visitor.post("/api/owners", "{\"name\":\"Forbidden Owner\", \"age\": 40}",
                "application/json", visitor.token()).statusCode()).isEqualTo(403);

        String oldId = admin.cookie("JSESSIONID");
        assertThat(admin.post("/logout", "", "application/x-www-form-urlencoded",
                admin.token()).statusCode()).isEqualTo(302);
        assertThat(admin.get("/api/pets").statusCode()).isEqualTo(302);
        try (HttpClient replay = HttpClient.newHttpClient()) {
            var response = replay.send(HttpRequest.newBuilder(uri("/api/pets"))
                    .header("Cookie", "JSESSIONID=" + oldId).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("location").orElseThrow()).endsWith("/login");
        }
    }

    @Test
    void newLoginExpiresPreviousSessionAndLogoutAllowsAnotherLogin() throws Exception {
        Browser first = new Browser();
        first.login("admin");
        Browser second = new Browser();
        second.login("admin");
        var expired = first.get("/api/pets");
        // The default expiration strategy returns a message, not protected JSON.
        assertThat(expired.body()).contains("session has been expired");
        assertThat(second.get("/api/pets").statusCode()).isEqualTo(200);
        assertThat(second.post("/logout", "", "application/x-www-form-urlencoded",
                second.token()).statusCode()).isEqualTo(302);
        Browser third = new Browser();
        third.login("admin");
        assertThat(third.get("/api/pets").statusCode()).isEqualTo(200);
        third.post("/logout", "", "application/x-www-form-urlencoded", third.token());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private class Browser {
        final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
        final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();

        HttpResponse<String> get(String path) throws Exception {
            return client.send(HttpRequest.newBuilder(uri(path)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        HttpResponse<String> post(String path, String body, String type, String token) throws Exception {
            var request = HttpRequest.newBuilder(uri(path)).header("Content-Type", type);
            if (token != null) request.header("X-CSRF-TOKEN", token);
            return client.send(request.POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                    HttpResponse.BodyHandlers.ofString());
        }

        void login(String user) throws Exception {
            var page = get("/login");
            assertThat(page.statusCode()).isEqualTo(200);
            var match = Pattern.compile("name=\"_csrf\" type=\"hidden\" value=\"([^\"]+)\"")
                    .matcher(page.body());
            assertThat(match.find()).isTrue();
            String beforeLogin = cookie("JSESSIONID");
            String beforeLoginToken = match.group(1);
            var response = post("/login", "username=" + user + "&password=" + user + "&_csrf="
                    + URLEncoder.encode(match.group(1), StandardCharsets.UTF_8),
                    "application/x-www-form-urlencoded", null);
            assertThat(response.statusCode()).isEqualTo(302);
            assertThat(response.headers().firstValue("location").orElseThrow()).endsWith("/api/pets");
            assertThat(response.headers().allValues("set-cookie").toString())
                    .contains("JSESSIONID=", "HttpOnly", "SameSite=Lax");
            assertThat(cookie("JSESSIONID")).isNotEqualTo(beforeLogin);
            assertThat(post("/api/owners", "{\"name\":\"Old token\", \"age\": 40}",
                    "application/json", beforeLoginToken).statusCode()).isEqualTo(403);
        }

        String token() throws Exception {
            var response = get("/csrf");
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.headers().firstValue("cache-control").orElseThrow()).contains("no-store");
            assertThat(response.body()).contains("X-CSRF-TOKEN");
            assertThat(cookies.getCookieStore().getCookies()).noneMatch(c -> c.getName().equals("XSRF-TOKEN"));
            var match = Pattern.compile("\"token\"\\s*:\\s*\"([^\"]+)\"").matcher(response.body());
            assertThat(match.find()).isTrue();
            return match.group(1);
        }

        String cookie(String name) {
            return cookies.getCookieStore().getCookies().stream()
                    .filter(cookie -> cookie.getName().equals(name)).findFirst().orElseThrow().getValue();
        }
    }
}