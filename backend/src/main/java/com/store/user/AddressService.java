package com.store.user;

import com.store.common.NotFoundException;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Address CRUD for one user; used by /me and by staff on /admin/users/{id}. */
@Service
@Transactional
public class AddressService {

    private final AddressRepository addresses;
    private final UserRepository users;

    public AddressService(AddressRepository addresses, UserRepository users) {
        this.addresses = addresses;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<AddressDto> list(long userId) {
        requireUser(userId);
        return addresses.findByUserIdOrderByIdAsc(userId).stream().map(AddressDto::from).toList();
    }

    public AddressDto create(long userId, AddressRequest req) {
        User user = requireUser(userId);
        List<Address> existing = addresses.findByUserIdOrderByIdAsc(userId);
        Address a = new Address();
        a.setUser(user);
        apply(a, req);
        boolean makeDefault = existing.isEmpty() || Boolean.TRUE.equals(req.isDefault());
        if (makeDefault) {
            existing.forEach(e -> e.setDefault(false));
        }
        a.setDefault(makeDefault);
        return AddressDto.from(addresses.save(a));
    }

    public AddressDto update(long userId, long addressId, AddressRequest req) {
        Address a = find(userId, addressId);
        apply(a, req);
        if (Boolean.TRUE.equals(req.isDefault())) {
            addresses.findByUserIdOrderByIdAsc(userId).forEach(e -> e.setDefault(e.getId().equals(a.getId())));
        } else if (Boolean.FALSE.equals(req.isDefault()) && a.isDefault()) {
            a.setDefault(false);
        }
        return AddressDto.from(a);
    }

    public void delete(long userId, long addressId) {
        Address a = find(userId, addressId);
        boolean wasDefault = a.isDefault();
        addresses.delete(a);
        addresses.flush();
        if (wasDefault) {
            addresses.findByUserIdOrderByIdAsc(userId).stream().findFirst().ifPresent(n -> n.setDefault(true));
        }
    }

    private Address find(long userId, long addressId) {
        return addresses.findByIdAndUserId(addressId, userId)
                .orElseThrow(() -> new NotFoundException("Address not found"));
    }

    private User requireUser(long userId) {
        return users.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
    }

    private static void apply(Address a, AddressRequest req) {
        a.setLabel(req.label() == null ? "" : req.label());
        a.setStreet(req.street());
        a.setCity(req.city());
        a.setPostalCode(req.postalCode());
        a.setCountry(req.country());
    }
}
