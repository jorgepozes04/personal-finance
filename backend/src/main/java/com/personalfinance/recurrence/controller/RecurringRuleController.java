package com.personalfinance.recurrence.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.recurrence.dto.RecurringRuleRequest;
import com.personalfinance.recurrence.dto.RecurringRuleResponse;
import com.personalfinance.recurrence.service.RecurringRuleService;

@RestController
@RequestMapping("/api/recurring-rules")
public class RecurringRuleController {

    private final RecurringRuleService service;

    public RecurringRuleController(RecurringRuleService service) {
        this.service = service;
    }

    @GetMapping
    public List<RecurringRuleResponse> listRecurringRules(@AuthenticationPrincipal AuthenticatedUser user) {
        return service.list(user.id()).stream().map(RecurringRuleResponse::from).toList();
    }

    @GetMapping("/{id}")
    public RecurringRuleResponse getRecurringRule(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id) {
        return RecurringRuleResponse.from(service.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringRuleResponse createRecurringRule(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody RecurringRuleRequest request) {
        return RecurringRuleResponse.from(service.create(user.id(), request));
    }
}
