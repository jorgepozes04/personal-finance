package com.personalfinance.card.controller;

import java.util.List;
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
import com.personalfinance.card.dto.CardRequest;
import com.personalfinance.card.dto.CardResponse;
import com.personalfinance.card.dto.UpdateCardRequest;
import com.personalfinance.card.model.CreditCard;
import com.personalfinance.card.service.CardService;

@RestController
@RequestMapping("/api/cards")
public class CardController {

    private final CardService service;

    public CardController(CardService service) {
        this.service = service;
    }

    @GetMapping
    public List<CardResponse> list(@AuthenticationPrincipal AuthenticatedUser user) {
        var availableLimits = service.availableLimits(user.id());
        return service.list(user.id()).stream()
                .map(card -> CardResponse.from(card, availableLimits.get(card.getId()))).toList();
    }

    @GetMapping("/{id}")
    public CardResponse get(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        return response(user.id(), service.get(user.id(), id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CardResponse create(@AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody CardRequest request) {
        return response(user.id(), service.create(user.id(), request));
    }

    @PutMapping("/{id}")
    public CardResponse update(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
            @Valid @RequestBody UpdateCardRequest request) {
        return response(user.id(), service.update(user.id(), id, request));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        service.delete(user.id(), id);
    }

    private CardResponse response(UUID userId, CreditCard card) {
        return CardResponse.from(card, service.availableLimit(userId, card.getId()));
    }
}
