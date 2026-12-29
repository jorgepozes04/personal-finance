package com.personalfinance.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.user.repository.UserRepository;

/** The switch is fixed here too, so that a run outside Maven (an IDE) does not pick it up from a developer's .env. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.demo-data=false")
class DemoDataOffIT {

    @Autowired
    private UserRepository users;

    @Test
    void noDemoUserExists() {
        assertThat(users.findByEmail("demo@example.com")).isEmpty();
    }
}
