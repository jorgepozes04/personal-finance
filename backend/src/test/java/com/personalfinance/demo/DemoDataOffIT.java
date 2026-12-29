package com.personalfinance.demo;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

import com.personalfinance.TestcontainersConfiguration;
import com.personalfinance.user.repository.UserRepository;

/** DEMO_DATA is fixed here so that a developer's .env with the switch on does not reach this test. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "DEMO_DATA=false")
class DemoDataOffIT {

    @Autowired
    private UserRepository users;

    @Test
    void noDemoUserExists() {
        assertThat(users.findByEmail("demo@example.com")).isEmpty();
    }
}
