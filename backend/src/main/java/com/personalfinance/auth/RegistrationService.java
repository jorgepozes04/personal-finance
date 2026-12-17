package com.personalfinance.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.category.InitialCategories;
import com.personalfinance.database.Constraints;
import com.personalfinance.user.User;
import com.personalfinance.user.UserRepository;

@Service
public class RegistrationService {

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final InitialCategories initialCategories;

    public RegistrationService(UserRepository users, PasswordEncoder passwordEncoder,
            InitialCategories initialCategories) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.initialCategories = initialCategories;
    }

    /**
     * The unique index on lower(email) is the only duplicate check, so concurrent requests are safe too.
     * The user and the initial categories are saved together: if either fails, neither remains.
     */
    @Transactional
    public User register(RegisterRequest request) {
        var user = new User(request.name(), request.email(), passwordEncoder.encode(request.password()));
        User saved;
        try {
            saved = users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.isViolated(e, "users_email_lower_key")) {
                throw new EmailAlreadyUsedException(e);
            }
            throw e;
        }
        initialCategories.createFor(saved.getId());
        return saved;
    }
}
