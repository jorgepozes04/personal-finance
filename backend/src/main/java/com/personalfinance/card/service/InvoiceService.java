package com.personalfinance.card.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.card.dto.InvoiceDetailResponse;
import com.personalfinance.card.dto.InvoiceResponse;
import com.personalfinance.card.model.Invoice;
import com.personalfinance.card.model.InvoiceSummary;
import com.personalfinance.card.repository.InvoiceRepository;
import com.personalfinance.card.validation.InvoiceMessages;
import com.personalfinance.shared.exception.ConflictException;
import com.personalfinance.shared.exception.InvalidFieldException;
import com.personalfinance.shared.exception.NotFoundException;
import com.personalfinance.shared.text.PortugueseOrder;
import com.personalfinance.shared.validation.FieldMessages;

/**
 * Invoices and their payment. Answers responses rather than entities because the status depends on today, which only
 * the service knows. Paying locks the invoice row, as purchases do, so a purchase never lands in an invoice that is
 * being paid. Paying creates no transaction and leaves the installments as they are (rule 5).
 */
@Service
public class InvoiceService {

    private final InvoiceRepository invoices;
    private final CardService cards;
    private final Clock clock;

    public InvoiceService(InvoiceRepository invoices, CardService cards, Clock clock) {
        this.invoices = invoices;
        this.cards = cards;
        this.clock = clock;
    }

    /** By due month. The card may be archived. */
    @Transactional(readOnly = true)
    public List<InvoiceResponse> listByCard(UUID userId, UUID cardId) {
        cards.get(userId, cardId);
        return responses(invoices.findSummariesByCard(userId, cardId));
    }

    /** The invoices due in the month, of every card, by card name. */
    @Transactional(readOnly = true)
    public List<InvoiceResponse> listByMonth(UUID userId, YearMonth month) {
        var byCardName = Comparator.comparing(InvoiceSummary::cardName, PortugueseOrder.ignoringCase())
                .thenComparing(summary -> summary.invoice().getCardId());
        return responses(invoices.findSummariesByDueMonth(userId, month.atDay(1)).stream().sorted(byCardName)
                .toList());
    }

    @Transactional(readOnly = true)
    public InvoiceDetailResponse get(UUID userId, UUID id) {
        return InvoiceDetailResponse.from(response(userId, id), invoices.findInstallments(userId, id));
    }

    /**
     * Only from the closing date, with a date from the closing date to today. Paying a paid invoice replaces the date.
     */
    @Transactional
    public InvoiceResponse pay(UUID userId, UUID id, LocalDate paidOn) {
        var today = LocalDate.now(clock);
        if (paidOn.isAfter(today)) {
            throw new InvalidFieldException("paidOn", FieldMessages.FUTURE);
        }
        var invoice = lock(userId, id);
        if (today.isBefore(invoice.getClosingOn())) {
            throw new ConflictException(InvoiceMessages.NOT_CLOSED);
        }
        if (paidOn.isBefore(invoice.getClosingOn())) {
            throw new InvalidFieldException("paidOn", InvoiceMessages.BEFORE_CLOSING);
        }
        invoice.pay(paidOn);
        return response(userId, id);
    }

    /** Changes nothing unless the invoice is paid. */
    @Transactional
    public InvoiceResponse unpay(UUID userId, UUID id) {
        lock(userId, id).unpay();
        return response(userId, id);
    }

    /** The first load of the invoice in the transaction, so it has the values committed before the lock. */
    private Invoice lock(UUID userId, UUID id) {
        return invoices.lockByIds(userId, List.of(id)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException(InvoiceMessages.NOT_FOUND));
    }

    /** Read after any change, so the total includes installments committed while the request waited for the lock. */
    private InvoiceResponse response(UUID userId, UUID id) {
        var summary = invoices.findSummary(userId, id)
                .orElseThrow(() -> new NotFoundException(InvoiceMessages.NOT_FOUND));
        return InvoiceResponse.from(summary, LocalDate.now(clock));
    }

    private List<InvoiceResponse> responses(List<InvoiceSummary> summaries) {
        var today = LocalDate.now(clock);
        return summaries.stream().map(summary -> InvoiceResponse.from(summary, today)).toList();
    }
}
