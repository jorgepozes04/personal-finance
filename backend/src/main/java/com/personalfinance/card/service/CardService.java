package com.personalfinance.card.service;

import java.math.BigDecimal;
import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.card.dto.CardRequest;
import com.personalfinance.card.dto.UpdateCardRequest;
import com.personalfinance.card.model.CardSummary;
import com.personalfinance.card.model.CreditCard;
import com.personalfinance.card.repository.CardRepository;
import com.personalfinance.card.repository.CardRepository.AvailableLimit;
import com.personalfinance.card.repository.PurchaseRepository;
import com.personalfinance.card.validation.CardMessages;
import com.personalfinance.shared.database.Constraints;
import com.personalfinance.shared.exception.ConflictException;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.exception.StaleVersionException;

@Service
public class CardService {

    private static final String UNIQUE_NAME = "credit_cards_user_name_key";
    /** The foreign keys from purchases and invoices to the card. */
    static final List<String> CARD_FOREIGN_KEYS = List.of("card_purchases_card_fkey", "invoices_card_fkey");

    private final CardRepository cards;
    private final PurchaseRepository purchases;

    public CardService(CardRepository cards, PurchaseRepository purchases) {
        this.cards = cards;
        this.purchases = purchases;
    }

    /** With their available limits. Active cards first, then by name ignoring case, then by id. */
    @Transactional(readOnly = true)
    public List<CardSummary> list(UUID userId) {
        return cards.findSummaries(userId).stream()
                .sorted(Comparator.comparing((CardSummary s) -> s.card().isArchived())
                        .thenComparing(s -> s.card().getName(), nameOrder())
                        .thenComparing(s -> s.card().getId()))
                .toList();
    }

    /** The limit minus the installments in unpaid invoices. */
    @Transactional(readOnly = true)
    public BigDecimal availableLimit(UUID userId, UUID id) {
        return cards.findAvailableLimit(userId, id).map(AvailableLimit::getAmount)
                .orElseThrow(() -> new NotFoundException(CardMessages.NOT_FOUND));
    }

    /** Card names in Portuguese order, ignoring case. */
    static Comparator<String> nameOrder() {
        var collator = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(Collator.SECONDARY);
        return collator::compare;
    }

    public CreditCard get(UUID userId, UUID id) {
        return cards.findByIdAndUserId(id, userId).orElseThrow(() -> new NotFoundException(CardMessages.NOT_FOUND));
    }

    @Transactional
    public CreditCard create(UUID userId, CardRequest request) {
        return save(new CreditCard(userId, request.name(), request.limit(), request.closingDay(), request.dueDay()));
    }

    @Transactional
    public CreditCard update(UUID userId, UUID id, UpdateCardRequest request) {
        var card = findForUpdate(userId, id);
        StaleVersionException.check(card.getVersion(), request.version());
        card.update(request.name(), request.limit(), request.closingDay(), request.dueDay(), request.archived());
        return save(card);
    }

    /** A card with purchases can only be archived. The foreign keys also refuse a purchase that arrives meanwhile. */
    @Transactional
    public void delete(UUID userId, UUID id) {
        var card = get(userId, id);
        if (purchases.existsByUserIdAndCardId(userId, id)) {
            throw new ConflictException(CardMessages.HAS_PURCHASES);
        }
        try {
            cards.delete(card);
            cards.flush();
        } catch (DataIntegrityViolationException e) {
            if (CARD_FOREIGN_KEYS.stream().anyMatch(name -> Constraints.isViolated(e, name))) {
                throw new ConflictException(CardMessages.HAS_PURCHASES, e);
            }
            throw e;
        }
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

    /** Locks the row until the end of the transaction. */
    private CreditCard findForUpdate(UUID userId, UUID id) {
        return cards.findForUpdateByIdAndUserId(id, userId)
                .orElseThrow(() -> new NotFoundException(CardMessages.NOT_FOUND));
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
