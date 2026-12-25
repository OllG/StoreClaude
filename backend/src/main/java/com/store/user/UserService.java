package com.store.user;

import com.store.common.AuditService;
import com.store.common.BadRequestException;
import com.store.common.ConflictException;
import com.store.common.EmailTokens;
import com.store.common.ForbiddenException;
import com.store.common.NotFoundException;
import com.store.common.PasswordPolicy;
import com.store.order.OrderRepository;
import com.store.order.OrderSummaryDto;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class UserService {

    private final UserRepository users;
    private final AddressRepository addresses;
    private final OrderRepository orders;
    private final PasswordEncoder encoder;
    private final Clock clock;
    private final AuditService audit;
    private final EmailTokens emailTokens;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository users, AddressRepository addresses, OrderRepository orders,
                       PasswordEncoder encoder, Clock clock, AuditService audit,
                       EmailTokens emailTokens, ApplicationEventPublisher events) {
        this.emailTokens = emailTokens;
        this.events = events;
        this.users = users;
        this.addresses = addresses;
        this.orders = orders;
        this.encoder = encoder;
        this.clock = clock;
        this.audit = audit;
    }

    /** Creates and saves a user. Email is trimmed and lower-cased; EMAIL_TAKEN if it exists. */
    public User create(String firstName, String lastName, String email, String phone, String rawPassword, Role role) {
        String normalized = normalizeEmail(email);
        if (users.existsByEmailIgnoreCase(normalized)) {
            throw emailTaken();
        }
        User u = new User();
        u.setEmail(normalized);
        u.setFirstName(firstName.trim());
        u.setLastName(lastName.trim());
        u.setPhone(phone == null ? "" : phone.trim());
        u.setPasswordHash(encoder.encode(rawPassword));
        u.setRole(role);
        u.setCreatedAt(clock.instant());
        return users.saveAndFlush(u);
    }

    /** A staff account whose password someone else chose, so it must be changed at the first login. */
    public UserDto createStaff(Long actorId, CreateEmployeeRequest req) {
        if (req.role() == Role.CUSTOMER) {
            throw new BadRequestException("Role must be EMPLOYEE, MANAGER or ADMIN");
        }
        PasswordPolicy.validate(req.password(), req.role());
        User u = create(req.firstName(), req.lastName(), req.email(), req.phone(), req.password(), req.role());
        u.setMustChangePassword(true);
        audit.record(actorId, "STAFF_CREATED", "USER", u.getId(), u.getEmail() + " as " + u.getRole());
        return UserDto.from(u);
    }

    /** The caller has verified the current password. */
    public User changeOwnPassword(long id, String rawPassword) {
        User u = lock(id);
        setPassword(u, rawPassword, false);
        audit.record(id, "PASSWORD_CHANGED", "USER", id, null);
        return u;
    }

    /** An admin sets a temporary password; the user must replace it at the next login. */
    public UserDto resetPassword(long actorId, long id, String rawPassword) {
        if (actorId == id) {
            throw new BadRequestException("Use the password change in your own account");
        }
        User u = lock(id);
        setPassword(u, rawPassword, true);
        audit.record(actorId, "PASSWORD_RESET", "USER", id, null);
        return UserDto.from(u);
    }

    private void setPassword(User u, String rawPassword, boolean mustChange) {
        PasswordPolicy.validate(rawPassword, u.getRole());
        u.setPasswordHash(encoder.encode(rawPassword));
        u.setMustChangePassword(mustChange);
        u.revokeTokens();
        if (u.getId() != null) {
            emailTokens.revokeAll(u.getId()); // a reset link requested earlier must not undo this
        }
    }

    @Transactional(readOnly = true)
    public UserDto get(long id) {
        return UserDto.from(find(id));
    }

    public UserDto updateProfile(long id, UpdateProfileRequest req) {
        User u = find(id);
        u.setFirstName(req.firstName().trim());
        u.setLastName(req.lastName().trim());
        u.setPhone(req.phone() == null ? "" : req.phone().trim());
        u.setPreferredShipmentMethod(req.preferredShipmentMethod());
        u.setLastParcelLockerCode(req.lastParcelLockerCode());
        return UserDto.from(u);
    }

    /** Only an ADMIN can search staff accounts; for everyone else the result is always limited to customers. */
    @Transactional(readOnly = true)
    public Page<UserDto> search(Role actorRole, String q, Role requestedRole, Pageable pageable) {
        Role role = actorRole == Role.ADMIN ? requestedRole : Role.CUSTOMER;
        Specification<User> spec = (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
                ps.add(cb.or(cb.like(cb.lower(root.get("email")), like),
                        cb.like(cb.lower(root.get("firstName")), like),
                        cb.like(cb.lower(root.get("lastName")), like),
                        cb.like(cb.lower(cb.concat(cb.concat(root.<String>get("firstName"), " "),
                                root.<String>get("lastName"))), like)));
            }
            if (role != null) {
                ps.add(cb.equal(root.get("role"), role));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
        return users.findAll(spec, pageable).map(UserDto::from);
    }

    @Transactional(readOnly = true)
    public UserDetailDto detail(Role actorRole, long id) {
        User u = find(id);
        requireCustomerOrAdmin(actorRole, u);
        List<AddressDto> addrs = addresses.findByUserIdOrderByIdAsc(id).stream().map(AddressDto::from).toList();
        List<OrderSummaryDto> userOrders = orders.findByUserIdOrderByCreatedAtDesc(id).stream()
                .map(OrderSummaryDto::from).toList();
        return new UserDetailDto(UserDto.from(u), addrs, userOrders);
    }

    /** Staff may see and edit customer data; staff accounts are for an ADMIN only. */
    @Transactional(readOnly = true)
    public void requireCustomerOrAdmin(Role actorRole, long targetId) {
        requireCustomerOrAdmin(actorRole, find(targetId));
    }

    public UserDto correctContact(long actorId, Role actorRole, long id, ContactUpdateRequest req) {
        User u = find(id);
        requireCustomerOrAdmin(actorRole, u);
        String before = u.getEmail() + ", " + u.getPhone();
        String oldEmail = u.getEmail();
        if (req.email() != null && !req.email().isBlank()) {
            String normalized = normalizeEmail(req.email());
            if (users.existsByEmailIgnoreCaseAndIdNot(normalized, id)) {
                throw emailTaken();
            }
            u.setEmail(normalized);
        }
        if (req.phone() != null) {
            u.setPhone(req.phone().trim());
        }
        users.flush();
        if (!oldEmail.equals(u.getEmail())) {
            emailTokens.revokeAll(id); // links sent to the old address must stop working
            u.setEmailChangedAt(clock.instant());
            events.publishEvent(new EmailChanged(oldEmail));
        }
        audit.record(actorId, "CONTACT_CHANGED", "USER", id, before + " -> " + u.getEmail() + ", " + u.getPhone());
        return UserDto.from(u);
    }

    public UserDto changeRole(long actorId, long id, Role role) {
        if (actorId == id) {
            throw new BadRequestException("You cannot change your own role");
        }
        User u = lock(id);
        Role before = u.getRole();
        if (role != Role.CUSTOMER && !u.isEmailVerified()) {
            throw new ConflictException("EMAIL_NOT_CONFIRMED", "This user has not confirmed the email yet");
        }
        u.setRole(role);
        if (before == Role.CUSTOMER && role != Role.CUSTOMER) {
            u.setMustChangePassword(true); // the old one only had to meet the weaker customer rules
        }
        audit.record(actorId, "ROLE_CHANGED", "USER", id, before + " -> " + role);
        return UserDto.from(u);
    }

    public UserDto setActive(long actorId, long id, boolean active) {
        if (actorId == id && !active) {
            throw new BadRequestException("You cannot deactivate your own account");
        }
        User u = lock(id);
        u.setActive(active);
        if (!active) {
            u.revokeTokens(); // old tokens stay dead even if the account is activated again
        }
        audit.record(actorId, active ? "ACTIVATED" : "DEACTIVATED", "USER", id, null);
        return UserDto.from(u);
    }

    private static void requireCustomerOrAdmin(Role actorRole, User target) {
        if (target.getRole() != Role.CUSTOMER && actorRole != Role.ADMIN) {
            throw new ForbiddenException("FORBIDDEN", "Only an admin can see or edit a staff account");
        }
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private User find(long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private User lock(long id) {
        return users.findForUpdate(id).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static ConflictException emailTaken() {
        return new ConflictException("EMAIL_TAKEN", "This email is already in use");
    }
}
