package com.personalfinance.demo;

import static java.util.stream.Collectors.toMap;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.personalfinance.auth.dto.RegisterRequest;
import com.personalfinance.auth.service.RegistrationService;
import com.personalfinance.card.dto.CardRequest;
import com.personalfinance.card.dto.InvoiceResponse;
import com.personalfinance.card.dto.PurchaseRequest;
import com.personalfinance.card.service.CardService;
import com.personalfinance.card.service.InvoiceService;
import com.personalfinance.card.service.PurchaseService;
import com.personalfinance.category.model.Category;
import com.personalfinance.category.service.CategoryService;
import com.personalfinance.recurrence.dto.RecurringRuleRequest;
import com.personalfinance.recurrence.service.RecurringRuleService;
import com.personalfinance.transaction.dto.CreateTransactionRequest;
import com.personalfinance.transaction.service.TransactionService;
import com.personalfinance.user.repository.UserRepository;

/**
 * Creates the demo account at startup, unless its e-mail is already registered. Goes through the services, so every
 * financial rule applies, in one transaction, so a failure leaves no half-filled account.
 */
@Component
@ConditionalOnProperty(name = "app.demo-data", havingValue = "true")
public class DemoDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataLoader.class);

    private final UserRepository users;
    private final RegistrationService registration;
    private final CategoryService categoryService;
    private final TransactionService transactions;
    private final RecurringRuleService rules;
    private final CardService cards;
    private final PurchaseService purchases;
    private final InvoiceService invoices;
    private final Clock clock;

    public DemoDataLoader(UserRepository users, RegistrationService registration, CategoryService categoryService,
            TransactionService transactions, RecurringRuleService rules, CardService cards,
            PurchaseService purchases, InvoiceService invoices, Clock clock) {
        this.users = users;
        this.registration = registration;
        this.categoryService = categoryService;
        this.transactions = transactions;
        this.rules = rules;
        this.cards = cards;
        this.purchases = purchases;
        this.invoices = invoices;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.findByEmail(DemoData.EMAIL).isPresent()) {
            return;
        }
        var today = LocalDate.now(clock);
        var plan = DemoData.plan(today);
        var userId = registration.register(new RegisterRequest(DemoData.NAME, DemoData.EMAIL, DemoData.PASSWORD))
                .getId();
        var categories = categoryService.list(userId).stream().collect(toMap(Category::getName, Category::getId));

        for (var t : plan.transactions()) {
            transactions.create(userId, new CreateTransactionRequest(t.description(), t.amount(), t.dueOn(),
                    categories.get(t.category()), t.settledOn()));
        }
        createRules(userId, today, plan, categories);
        createCard(userId, plan, categories);
        log.info("Demo data created for {}", DemoData.EMAIL);
    }

    /** The occurrences already due are settled, or the demo would open full of overdue bills. */
    private void createRules(UUID userId, LocalDate today, DemoData.Plan plan, Map<String, UUID> categories) {
        for (var rule : plan.rules()) {
            rules.create(userId, new RecurringRuleRequest(rule.description(), rule.amount(), rule.dayOfMonth(),
                    categories.get(rule.category()), rule.startsOn(), null));
        }
        for (var occurrence : transactions.list(userId, YearMonth.from(today))) {
            if (occurrence.getRuleId() != null && occurrence.getDueOn().isBefore(today)) {
                transactions.settle(userId, occurrence.getId(), occurrence.getDueOn());
            }
        }
    }

    /** Every purchase comes before the payments: a purchase cannot land in a paid invoice. */
    private void createCard(UUID userId, DemoData.Plan plan, Map<String, UUID> categories) {
        var card = plan.card();
        var cardId = cards.create(userId,
                new CardRequest(card.name(), card.limit(), card.closingDay(), card.dueDay())).getId();
        for (var p : plan.purchases()) {
            purchases.create(userId, new PurchaseRequest(cardId, p.description(), p.amount(), p.installmentCount(),
                    p.purchasedOn(), categories.get(p.category())));
        }
        var invoiceIds = invoices.listByCard(userId, cardId).stream()
                .collect(toMap(InvoiceResponse::dueMonth, InvoiceResponse::id));
        for (var payment : plan.payments()) {
            invoices.pay(userId, invoiceIds.get(payment.dueMonth()), payment.paidOn());
        }
    }
}
