package com.personalfinance.card.service;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.personalfinance.card.dto.CardRequest;
import com.personalfinance.card.dto.UpdateCardRequest;
import com.personalfinance.card.model.CreditCard;
import com.personalfinance.card.repository.CardRepository;
import com.personalfinance.card.validation.CardMessages;
import com.personalfinance.shared.database.Constraints;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;

@Service
public class CardService {

    private static final String UNIQUE_NAME = "credit_cards_user_name_key";

    private final CardRepository cards;

    public CardService(CardRepository cards) {
        this.cards = cards;
    }

    /** Active cards first, then by name ignoring case, then by id. */
    public List<CreditCard> list(UUID userId) {
        var collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(Collator.SECONDARY);
        return cards.findByUserId(userId).stream()
                .sorted(Comparator.comparing(CreditCard::isArchived)
                        .thenComparing(CreditCard::getName, collator)
                        .thenComparing(CreditCard::getId))
                .toList();
    }

    public CreditCard get(UUID userId, UUID id) {
        return cards.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException(CardMessages.NOT_FOUND));
    }

    public CreditCard create(UUID userId, CardRequest request) {
        return save(new CreditCard(userId, request.name(), request.limit(), request.closingDay(), request.dueDay()));
    }

    public CreditCard update(UUID userId, UUID id, UpdateCardRequest request) {
        var card = get(userId, id);
        card.update(request.name(), request.limit(), request.closingDay(), request.dueDay(), request.archived());
        return save(card);
    }

    public void delete(UUID userId, UUID id) {
        cards.delete(get(userId, id));
        cards.flush();
    }

    /** The card must be the user's own, and not archived unless it is {@code current}, which may be null. */
    public CreditCard requireUsable(UUID userId, UUID cardId, CreditCard current) {
        var card = cards.findByIdAndUserId(cardId, userId)
                .orElseThrow(() -> new InvalidFieldException("cardId", CardMessages.REQUIRED));
        var alreadyUsed = current != null && current.getId().equals(card.getId());
        if (card.isArchived() && !alreadyUsed) {
            throw new InvalidFieldException("cardId", CardMessages.ARCHIVED);
        }
        return card;
    }

    /** The unique index is the only duplicate check, so concurrent requests are safe too. */
    private CreditCard save(CreditCard card) {
        try {
            return cards.saveAndFlush(card);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.isViolated(e, UNIQUE_NAME)) {
                throw new InvalidFieldException("name", CardMessages.DUPLICATE);
            }
            throw e;
        }
    }
}
