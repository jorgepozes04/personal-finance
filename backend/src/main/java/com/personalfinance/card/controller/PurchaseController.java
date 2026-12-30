package com.personalfinance.card.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import com.personalfinance.auth.security.AuthenticatedUser;
import com.personalfinance.card.dto.PurchaseRequest;
import com.personalfinance.card.dto.PurchaseResponse;
import com.personalfinance.card.dto.UpdatePurchaseRequest;
import com.personalfinance.card.service.PurchaseService;

@RestController
@RequestMapping("/api/purchases")
public class PurchaseController {

    private final PurchaseService service;

    public PurchaseController(PurchaseService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public PurchaseResponse getPurchase(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return PurchaseResponse.from(service.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PurchaseResponse createPurchase(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody PurchaseRequest request) {
        return PurchaseResponse.from(service.create(user.id(), request));
    }

    /** Replaces the installments. An edit from an older version answers 409 with the code STALE_VERSION. */
    @PutMapping("/{id}")
    public PurchaseResponse updatePurchase(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdatePurchaseRequest request) {
        return PurchaseResponse.from(service.update(user.id(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePurchase(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        service.delete(user.id(), id);
    }
}
