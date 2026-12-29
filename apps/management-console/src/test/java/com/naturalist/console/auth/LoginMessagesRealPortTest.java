package com.naturalist.console.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * What the login page says at the addresses a refused login and a logout redirect to. Their parameters have no
 * value, which only a real port reads as a browser's request is read: {@code MockMvc} makes such a parameter null.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoginMessagesRealPortTest {

    private static final String LOGIN_FAILED = "Login failed. Please check your username and password.";
    private static final String LOGGED_OUT = "You have been logged out.";

    @LocalServerPort
    int port;

    @Test
    void afterARefusedLogin_saysThatItFailed() throws Exception {
        assertThat(page("/login?error")).contains(LOGIN_FAILED).doesNotContain(LOGGED_OUT);
    }

    @Test
    void afterALogout_saysSo() throws Exception {
        assertThat(page("/login?logout")).contains(LOGGED_OUT).doesNotContain(LOGIN_FAILED);
    }

    @Test
    void otherwise_saysNeither() throws Exception {
        assertThat(page("/login")).doesNotContain(LOGIN_FAILED, LOGGED_OUT);
    }

    private String page(String path) throws Exception {
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpResponse<String> response = client.send(
                    HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(response.statusCode()).isEqualTo(200);
            return response.body();
        }
    }
}
