package com.personalfinance.auth.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.auth.dto.RegisterRequest;
import com.personalfinance.auth.exception.EmailAlreadyUsedException;
import com.personalfinance.category.service.InitialCategories;
import com.personalfinance.shared.database.Constraints;
import com.personalfinance.user.model.User;
import com.personalfinance.user.repository.UserRepository;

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
