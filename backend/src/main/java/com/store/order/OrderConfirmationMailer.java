package com.store.order;

import jakarta.mail.MessagingException;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails the order confirmation after the order is committed, on another thread, so a slow or failing mail server
 * never delays or loses an order. There is no retry. Sends nothing while no mail account is configured.
 * <p>
 * Guest addresses are not verified, so the text holds nothing the customer typed (no name, no address): the shop
 * cannot be used to send someone else's message to a stranger.
 */
@Component
public class OrderConfirmationMailer {

    private static final Logger log = LoggerFactory.getLogger(OrderConfirmationMailer.class);
    private static final DateTimeFormatter DUE =
            DateTimeFormatter.ofPattern("d MMMM yyyy, HH:mm z", Locale.ENGLISH).withZone(ZoneId.of("Europe/Warsaw"));

    private final JavaMailSender sender;
    private final String from;
    private final String fromName;
    private final String siteUrl;

    public OrderConfirmationMailer(JavaMailSender sender, @Value("${spring.mail.username:}") String from,
                                   @Value("${app.mail.from-name}") String fromName,
                                   @Value("${app.mail.site-url}") String siteUrl) {
        this.sender = sender;
        this.from = from.trim();
        this.fromName = fromName;
        this.siteUrl = siteUrl.replaceAll("/+$", "");
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void send(OrderPlaced event) {
        if (from.isEmpty()) {
            return;
        }
        OrderDto order = event.order();
        try {
            var message = sender.createMimeMessage();
            var helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
            helper.setFrom(from, fromName);
            helper.setTo(event.email());
            helper.setSubject("Your order " + order.orderNumber());
            helper.setText(text(order));
            sender.send(message);
        } catch (MailException | MessagingException | UnsupportedEncodingException e) {
            // no address or password in the log
            log.warn("Could not send the confirmation of order {}: {}", order.orderNumber(), e.getClass().getSimpleName());
        }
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
