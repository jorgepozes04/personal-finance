package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.user.repository.UserRepository;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties = { // expected outage stack traces
        "logging.level.org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter=OFF",
        "logging.level.org.apache.catalina.core.ContainerBase=OFF" })
class LoginOutageIT {

    @LocalServerPort
    private int port;

    @MockitoBean
    private UserRepository users;

    @Test
    void databaseOutageDuringLoginIsNotReportedAsWrongPassword() {
        when(users.findByEmail(anyString())).thenThrow(new DataAccessResourceFailureException("database down"));
        var client = new ApiClient(port);

        var response = client.postForm("/api/auth/login",
                Map.of("email", "ana@example.com", "password", "senha-segura"));

        assertThat(response.statusCode()).isEqualTo(500);
    }

    @Test
    void anOutageDoesNotCountAsALoginFailure() {
        when(users.findByEmail(anyString())).thenThrow(new DataAccessResourceFailureException("database down"));
        var client = new ApiClient(port);

        for (int i = 0; i < 6; i++) {
            var response = client.postForm("/api/auth/login",
                    Map.of("email", "bia@example.com", "password", "senha-segura"));

            assertThat(response.statusCode()).isEqualTo(500);
        }
    }
}
