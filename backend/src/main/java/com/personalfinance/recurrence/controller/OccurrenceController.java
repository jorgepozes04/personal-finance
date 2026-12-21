package com.personalfinance.recurrence.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.recurrence.service.OccurrenceService;
import com.personalfinance.transaction.dto.TransactionResponse;

/** The one route of a transaction that needs its rule. It is here because {@code transaction} does not know rules. */
@RestController
@RequestMapping("/api/transactions")
public class OccurrenceController {

    private final OccurrenceService service;

    public OccurrenceController(OccurrenceService service) {
        this.service = service;
    }

    /** Changes nothing unless the transaction is skipped. */
    @DeleteMapping("/{id}/skip")
    public TransactionResponse reactivateTransaction(@AuthenticationPrincipal AuthenticatedUser user,
            @PathVariable UUID id) {
        return TransactionResponse.from(service.reactivate(user.id(), id));
    }
}
