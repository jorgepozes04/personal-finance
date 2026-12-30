package com.personalfinance.auth.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

class LoginThrottleFilterTest {

    @Test
    void theKeyIsTheNormalizedEmail() {
        assertThat(LoginThrottleFilter.emailOf(login(" Ana@Example.com "))).isEqualTo("ana@example.com");
    }

    @Test
    void anEmailNoAccountCanHaveIsNoKey() {
        var longest = "a".repeat(242) + "@example.com";

        assertThat(LoginThrottleFilter.emailOf(login(" " + longest + " "))).isEqualTo(longest);
        assertThat(LoginThrottleFilter.emailOf(login("a" + longest))).isNull();
        assertThat(LoginThrottleFilter.emailOf(login("   "))).isNull();
        assertThat(LoginThrottleFilter.emailOf(new MockHttpServletRequest("POST", "/api/auth/login"))).isNull();
    }

    private static MockHttpServletRequest login(String email) {
        var request = new MockHttpServletRequest("POST", "/api/auth/login");
        request.addParameter("email", email);
        return request;
    }
}
