package com.personalfinance.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.category.service.InitialCategories;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT, properties =
        "logging.level.org.apache.catalina.core.ContainerBase=OFF") // Tomcat logs the injected failure
class RegistrationRollbackIT {

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    private InitialCategories initialCategories;

    @Test
    void failureCreatingCategoriesLeavesNoUser() {
        doThrow(new DataAccessResourceFailureException("database down")).when(initialCategories).createFor(any());
        var email = "rollback-" + UUID.randomUUID() + "@example.com";

        var response = new ApiClient(port).postJson("/api/auth/register",
                "{\"name\":\"Ana\",\"email\":\"" + email + "\",\"password\":\"senha-segura\"}");

        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM users WHERE email = ?", Integer.class, email))
                .isZero();
    }
}
