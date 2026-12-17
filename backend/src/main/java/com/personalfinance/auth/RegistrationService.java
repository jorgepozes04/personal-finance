package com.personalfinance.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.personalfinance.database.Constraints;
import com.personalfinance.user.User;
import com.personalfinance.user.UserRepository;

@Service
public class RegistrationService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(UserRepository users, PasswordEncoder passwordEncoder) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
    }

    /** The unique index on lower(email) is the only duplicate check, so concurrent requests are safe too. */
    public User register(RegisterRequest request) {
        var user = new User(request.name(), request.email(), passwordEncoder.encode(request.password()));
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.isViolated(e, "users_email_lower_key")) {
                throw new EmailAlreadyUsedException(e);
            }
            throw e;
        }
    }
}
