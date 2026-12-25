package com.store.common;

import com.store.auth.PasswordResetRequested;
import com.store.auth.UserRegistered;
import com.store.order.OrderDto;
import com.store.order.OrderPlaced;
import com.store.order.OrderShipped;
import com.store.user.EmailChanged;
import jakarta.mail.MessagingException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails about accounts and orders, sent once the change is committed, on another thread, so a slow or failing
 * mail server never delays or loses either. There is no retry. Sends nothing while no mail account is configured.
 * <p>
 * Addresses are not verified, so the texts hold nothing the customer typed (no name, no address): the shop cannot
 * be used to send someone else's message to a stranger.
 */
@Component
public class StoreMailer {

    private static final Logger log = LoggerFactory.getLogger(StoreMailer.class);
    private static final DateTimeFormatter DUE =
            DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm z", Locale.ENGLISH).withZone(ZoneId.of("Europe/Warsaw"));

    /** Nobody gets more than this from the shop in a day, so it cannot be used to flood a mailbox. */
    static final int MAX_PER_ADDRESS_PER_DAY = 10;

    private final JavaMailSender sender;
    /** Send times of the last day per address, in memory (one backend instance). Least recently used go first. */
    private final Map<String, Deque<Instant>> recent = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<Instant>> eldest) {
            return size() > 10_000;
        }
    };
    private final String from;
    private final String fromName;
    private final String siteUrl;

    public StoreMailer(JavaMailSender sender, @Value("${spring.mail.username:}") String from,
                                   @Value("${app.mail.from-name}") String fromName,
                                   @Value("${app.mail.site-url}") String siteUrl) {
        // Google shows app passwords in groups of four; the spaces are not part of the password.
        if (sender instanceof JavaMailSenderImpl impl && impl.getPassword() != null) {
            impl.setPassword(impl.getPassword().replaceAll("\\s", ""));
        }
        this.sender = sender;
        this.from = from.trim();
        this.fromName = fromName;
        this.siteUrl = siteUrl.replaceAll("/+$", "");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void orderPlaced(OrderPlaced event) {
        send(event.email(), "Your order " + event.order().orderNumber(), () -> text(event.order()),
                "confirmation of order " + event.order().orderNumber());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void orderShipped(OrderShipped event) {
        // the delivery company's tracking number, not the store's order number
        send(event.email(), "Your parcel has been shipped", () -> """
                Your parcel is on its way.

                Delivery company: %s
                Tracking number: %s

                Use this number with the delivery company to follow your parcel.
                """.formatted(Objects.requireNonNullElse(event.carrier(), "-"), event.trackingNumber()),
                "shipping notice for order " + event.orderNumber());
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void userRegistered(UserRegistered event) {
        // The token is after "#", so it is never sent to a server or written to an access log.
        send(event.email(), "Confirm your email for " + fromName, () -> """
                Confirm your email address to activate your account:

                %s/confirm-email#token=%s

                The link works for 24 hours. If you did not register, do not open it; you can ignore this message.
                """.formatted(siteUrl, event.token()), "confirmation email");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void passwordResetRequested(PasswordResetRequested event) {
        send(event.email(), "Reset your password for " + fromName, () -> """
                Choose a new password here:

                %s/reset-password#token=%s

                The link works once, for 1 hour. If you did not ask for it, ignore this message; nothing changes.
                """.formatted(siteUrl, event.token()), "password reset email");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void emailChanged(EmailChanged event) {
        send(event.oldEmail(), "Your email address was changed", () -> """
                The store's staff changed the email address of your account, so you can no longer log in with this one.

                If you did not ask for that, contact the store.
                """, "email change notice");
    }

    private void send(String to, String subject, Supplier<String> text, String what) {
        // the seeded customers and guests have made-up example.com / example.pl addresses
        if (from.isEmpty() || to.toLowerCase(Locale.ROOT).matches(".*@example\\.(com|pl)")) {
            return;
        }
        if (!withinDailyLimit(to)) {
            log.warn("Not sending the {}: this address already got {} emails today", what, MAX_PER_ADDRESS_PER_DAY);
            return;
        }
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from, fromName);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(text.get());
            sender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            // no address or password in the log
            log.warn("Could not send the {}: {}", what, e.getClass().getSimpleName());
        }
    }

    private synchronized boolean withinDailyLimit(String to) {
        Instant now = Instant.now();
        Deque<Instant> times = recent.computeIfAbsent(to.toLowerCase(Locale.ROOT), k -> new ArrayDeque<>());
        while (!times.isEmpty() && times.peekFirst().isBefore(now.minus(Duration.ofDays(1)))) {
            times.pollFirst();
        }
        if (times.size() >= MAX_PER_ADDRESS_PER_DAY) {
            return false;
        }
        times.addLast(now);
        return true;
    }

    private String text(OrderDto order) {
        StringBuilder items = new StringBuilder();
        order.items().forEach(i -> items.append("  %d x %s, %s PLN each%n"
                .formatted(i.quantity(), i.productName(), i.unitPrice().toPlainString())));
        return """
                Thank you for your order.

                Order number: %s

                %s
                Total: %s PLN

                Please pay by %s. An unpaid order is cancelled automatically after that.

                Track your order at %s/track with the order number and this email address.

                If you did not place this order, you can ignore this message.
                """.formatted(order.orderNumber(), items, order.totalAmount().toPlainString(),
                DUE.format(order.paymentDueAt()), siteUrl);
    }
}
