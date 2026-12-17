package com.personalfinance.category;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

import tools.jackson.databind.ObjectMapper;

/** Keeps the SQL list of initial categories (migration) equal to the Java one (registration). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class InitialCategoriesMigrationIT {

    private static final String SCHEMA = "migration_check";
    private static final String CATEGORIES = "SELECT name, type, color FROM %s.categories WHERE user_id = ?";

    @LocalServerPort
    private int port;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationGivesExistingUsersTheSameCategoriesAsRegistration() {
        jdbcTemplate.execute("CREATE SCHEMA " + SCHEMA);
        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).target("1").load().migrate();
        var existingUser = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO " + SCHEMA + ".users (id, name, email, password_hash) VALUES (?, ?, ?, ?)",
                existingUser, "Antiga", "antiga-" + existingUser + "@example.com", "hash");

        Flyway.configure().dataSource(dataSource).schemas(SCHEMA).load().migrate();

        var registeredUser = UUID.fromString(new ObjectMapper()
                .readTree(ApiClient.loggedIn(port).get("/api/auth/me").body()).get("id").asString());
        var migrated = categoriesOf(SCHEMA, existingUser);
        var registered = categoriesOf("public", registeredUser);
        assertThat(migrated).hasSize(9);
        assertThat(migrated).containsExactlyInAnyOrderElementsOf(registered);
    }

    private List<Map<String, Object>> categoriesOf(String schema, UUID userId) {
        return jdbcTemplate.queryForList(CATEGORIES.formatted(schema), userId);
    }
}
