package com.store.user;

import com.store.common.BadRequestException;
import com.store.common.ConflictException;
import com.store.common.ForbiddenException;
import com.store.common.NotFoundException;
import com.store.order.OrderRepository;
import com.store.order.OrderSummaryDto;
import jakarta.persistence.criteria.Predicate;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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

    public UserService(UserRepository users, AddressRepository addresses, OrderRepository orders,
                       PasswordEncoder encoder, Clock clock) {
        this.users = users;
        this.addresses = addresses;
        this.orders = orders;
        this.encoder = encoder;
        this.clock = clock;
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

    @Transactional(readOnly = true)
    public Page<UserDto> search(String q, Role role, Pageable pageable) {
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
    public UserDetailDto detail(long id) {
        User u = find(id);
        List<AddressDto> addrs = addresses.findByUserIdOrderByIdAsc(id).stream().map(AddressDto::from).toList();
        List<OrderSummaryDto> userOrders = orders.findByUserIdOrderByCreatedAtDesc(id).stream()
                .map(OrderSummaryDto::from).toList();
        return new UserDetailDto(UserDto.from(u), addrs, userOrders);
    }

    /** Staff may edit customer data; only an ADMIN may edit the contact data or addresses of staff accounts. */
    @Transactional(readOnly = true)
    public void requireMayEdit(Role actorRole, long targetId) {
        requireMayEdit(actorRole, find(targetId));
    }

    public UserDto correctContact(Role actorRole, long id, ContactUpdateRequest req) {
        User u = find(id);
        requireMayEdit(actorRole, u);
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
        return UserDto.from(u);
    }

    public UserDto changeRole(long actorId, long id, Role role) {
        if (actorId == id) {
            throw new BadRequestException("You cannot change your own role");
        }
        User u = find(id);
        u.setRole(role);
        return UserDto.from(u);
    }

    public UserDto setActive(long actorId, long id, boolean active) {
        if (actorId == id && !active) {
            throw new BadRequestException("You cannot deactivate your own account");
        }
        User u = find(id);
        u.setActive(active);
        return UserDto.from(u);
    }

    private static void requireMayEdit(Role actorRole, User target) {
        if (target.getRole() != Role.CUSTOMER && actorRole != Role.ADMIN) {
            throw new ForbiddenException("FORBIDDEN", "Only an admin can edit a staff account");
        }
    }

    public static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private User find(long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static ConflictException emailTaken() {
        return new ConflictException("EMAIL_TAKEN", "This email is already in use");
    }
}
