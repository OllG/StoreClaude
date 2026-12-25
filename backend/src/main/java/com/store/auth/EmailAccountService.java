package com.store.auth;

import com.store.common.ApiException;
import com.store.common.AuditService;
import com.store.common.EmailTokens;
import com.store.common.EmailTokens.Purpose;
import com.store.common.PasswordPolicy;
import com.store.user.Role;
import com.store.user.User;
import com.store.user.UserRepository;
import com.store.user.UserService;
import java.time.Clock;
import java.time.Duration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * What an emailed link allows: confirming a new account and, for customers, choosing a new password. Staff
 * passwords are reset by an admin only. Requests for a link always look successful, so they reveal no accounts.
 */
@Service
@Transactional
public class EmailAccountService {

    /** Otherwise anyone who can change a customer's email could take over the account with a reset link. */
    private static final Duration NO_RESET_AFTER_EMAIL_CHANGE = Duration.ofDays(3);

    private final UserRepository users;
    private final EmailTokens tokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public EmailAccountService(UserRepository users, EmailTokens tokens, PasswordEncoder encoder, AuditService audit,
                               ApplicationEventPublisher events, Clock clock) {
        this.clock = clock;
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.audit = audit;
        this.events = events;
    }

    public void confirmEmail(String token) {
        long id = tokens.consume(token, Purpose.CONFIRM_EMAIL).orElseThrow(EmailAccountService::invalidLink);
        users.findForUpdate(id).orElseThrow(EmailAccountService::invalidLink).setEmailVerified(true);
    }

    public void resendConfirmation(String email) {
        users.findByEmail(UserService.normalizeEmail(email))
                .filter(u -> !u.isEmailVerified() && u.isActive())
                // only while the first link is valid; after that the address can be registered again
                .filter(u -> tokens.stillValid(u.getId(), Purpose.CONFIRM_EMAIL))
                .filter(u -> !tokens.recentlyIssued(u.getId(), Purpose.CONFIRM_EMAIL))
                .ifPresent(u -> events.publishEvent(
                        new UserRegistered(u.getEmail(), tokens.issue(u.getId(), Purpose.CONFIRM_EMAIL))));
    }

    public void forgotPassword(String email) {
        users.findByEmail(UserService.normalizeEmail(email))
                .filter(u -> u.getRole() == Role.CUSTOMER && u.isActive() && !emailJustChanged(u))
                .filter(u -> !tokens.recentlyIssued(u.getId(), Purpose.RESET_PASSWORD))
                .ifPresent(u -> events.publishEvent(
                        new PasswordResetRequested(u.getEmail(), tokens.issue(u.getId(), Purpose.RESET_PASSWORD))));
    }

    /** Also confirms the email, because the link proves that the mailbox is theirs. Ends all sessions. */
    public void resetPassword(String token, String password) {
        long id = tokens.consume(token, Purpose.RESET_PASSWORD).orElseThrow(EmailAccountService::invalidLink);
        User u = users.findForUpdate(id).filter(x -> x.getRole() == Role.CUSTOMER && x.isActive() && !emailJustChanged(x))
                .orElseThrow(EmailAccountService::invalidLink);
        PasswordPolicy.validate(password, u.getRole()); // a rejected password rolls back, so the link still works
        u.setPasswordHash(encoder.encode(password));
        u.setMustChangePassword(false);
        u.setEmailVerified(true);
        u.revokeTokens();
        tokens.revokeAll(id);
        audit.record(id, "PASSWORD_RESET_BY_EMAIL", "USER", id, null);
    }

    private boolean emailJustChanged(User u) {
        return u.getEmailChangedAt() != null
                && u.getEmailChangedAt().isAfter(clock.instant().minus(NO_RESET_AFTER_EMAIL_CHANGE));
    }

    private static ApiException invalidLink() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_LINK",
                "This link is not valid any more; please ask for a new one");
    }
}
