package com.personalfinance.card.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.personalfinance.card.model.CreditCard;

/** Not a JpaRepository: owned tables must never be read by id alone (ADR 0004). */
public interface CardRepository extends Repository<CreditCard, UUID> {

    List<CreditCard> findByUserId(UUID userId);

    Optional<CreditCard> findByIdAndUserId(UUID id, UUID userId);

    <S extends CreditCard> S saveAndFlush(S card);

    void delete(CreditCard card);

    void flush();
}
