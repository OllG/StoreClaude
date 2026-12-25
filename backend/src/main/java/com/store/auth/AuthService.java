package com.store.auth;

import com.store.auth.AuthDtos.AuthResponse;
import com.store.auth.AuthDtos.ChangePasswordRequest;
import com.store.auth.AuthDtos.LoginRequest;
import com.store.auth.AuthDtos.RegisterRequest;
import com.store.auth.AuthDtos.RegisterResponse;
import com.store.common.EmailTokens;
import com.store.common.EmailsPerIp;
import com.store.common.BadRequestException;
import com.store.common.ForbiddenException;
import com.store.common.JwtService;
import com.store.common.NotFoundException;
import com.store.common.PasswordPolicy;
import com.store.common.UnauthorizedException;
import com.store.user.Role;
import com.store.user.User;
import com.store.user.UserDto;
import com.store.user.UserRepository;
import com.store.user.UserService;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserService userService;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final LoginThrottle throttle;
    private final ApplicationEventPublisher events;
    private final EmailTokens tokens;
    private final EmailsPerIp emailsPerIp;
    /** Without a mail account no link can be sent, so new accounts are confirmed at once. */
    private final boolean confirmByEmail;
    /** Compared when the email is unknown, so such a login takes as long as one with a wrong password. */
    private final String dummyHash;

    public AuthService(UserService userService, UserRepository users, PasswordEncoder encoder, JwtService jwt,
                       LoginThrottle throttle, ApplicationEventPublisher events, EmailTokens tokens, EmailsPerIp emailsPerIp,
                       @Value("${spring.mail.username:}") String mailAccount) {
        this.tokens = tokens;
        this.emailsPerIp = emailsPerIp;
        this.confirmByEmail = !mailAccount.isBlank();
        this.userService = userService;
        this.users = users;
        this.encoder = encoder;
        this.jwt = jwt;
        this.throttle = throttle;
        this.events = events;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    public RegisterResponse register(RegisterRequest req, String ip) {
        PasswordPolicy.validate(req.password(), Role.CUSTOMER);
        emailsPerIp.use(ip, UserService.normalizeEmail(req.email()));
        User u = abandonedRegistration(req);
        if (u == null) {
            u = userService.create(req.firstName(), req.lastName(), req.email(), req.phone(), req.password(),
                    Role.CUSTOMER);
        }
        if (!confirmByEmail) {
            u.setEmailVerified(true);
            return new RegisterResponse(jwt.generate(u), UserDto.from(u), false);
        }
        u.setEmailVerified(false);
        events.publishEvent(new UserRegistered(u.getEmail(), tokens.issue(u.getId(), EmailTokens.Purpose.CONFIRM_EMAIL)));
        return new RegisterResponse(null, null, true);
    }

    /**
     * An account that was never confirmed and whose link has expired is taken over by a new registration, so
     * that nobody can hold another person's address for good. Null when there is none.
     */
    private User abandonedRegistration(RegisterRequest req) {
        // Locked before the checks, so that a confirmation happening right now is seen.
        User u = users.findIdByEmail(UserService.normalizeEmail(req.email())).flatMap(users::findForUpdate).orElse(null);
        if (u == null || u.getRole() != Role.CUSTOMER || !u.isActive() || u.isEmailVerified() || tokens.stillValid(u.getId(), EmailTokens.Purpose.CONFIRM_EMAIL)) {
            return null; // create() reports a taken email
        }
        u.setFirstName(req.firstName().trim());
        u.setLastName(req.lastName().trim());
        u.setPhone(req.phone() == null ? "" : req.phone().trim());
        u.setPasswordHash(encoder.encode(req.password()));
        return u;
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest req, String ip) {
        String email = UserService.normalizeEmail(req.email());
        throttle.check(email, ip);
        User u = users.findByEmail(email).orElse(null);
        boolean matches = encoder.matches(req.password(), u == null ? dummyHash : u.getPasswordHash());
        if (u == null || !matches) {
            throttle.failed(email, ip);
            log.warn("Failed login for {} from {}", printable(email), printable(ip));
            throw new UnauthorizedException("BAD_CREDENTIALS", "Invalid email or password");
        }
        throttle.succeeded(email, ip);
        if (!u.isEmailVerified()) {
            throw new ForbiddenException("EMAIL_NOT_CONFIRMED", "Confirm your email first, with the link we sent you");
        }
        if (!u.isActive()) {
            throw new ForbiddenException("ACCOUNT_INACTIVE", "This account is deactivated");
        }
        return new AuthResponse(jwt.generate(u), UserDto.from(u));
    }

    /** Needs the current password. A wrong one is 400, not 401, because a 401 logs the user out in the frontend. */
    public AuthResponse changePassword(long userId, ChangePasswordRequest req, String ip) {
        // Locked before the check: parallel guesses are counted one by one, and a reset in between is noticed.
        User u = users.findForUpdate(userId).orElseThrow(() -> new NotFoundException("User not found"));
        throttle.check(u.getEmail(), ip);
        if (!encoder.matches(req.currentPassword(), u.getPasswordHash())) {
            throttle.failed(u.getEmail(), ip);
            log.warn("Wrong current password for user {} from {}", userId, printable(ip));
            throw new BadRequestException("The current password is not correct");
        }
        throttle.succeeded(u.getEmail(), ip);
        if (req.newPassword().equals(req.currentPassword())) {
            throw new BadRequestException("The new password must be different from the current one");
        }
        User changed = userService.changeOwnPassword(userId, req.newPassword());
        return new AuthResponse(jwt.generate(changed), UserDto.from(changed));
    }

    /** User input in a log line must not be able to start a new line. */
    private static String printable(String s) {
        return s.replaceAll("\\p{Cntrl}", "_");
    }
}
