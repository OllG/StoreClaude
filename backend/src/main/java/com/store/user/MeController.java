package com.store.user;

import com.store.common.AuthPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/me")
@PreAuthorize("hasRole('CUSTOMER')")
public class MeController {

    private final UserService users;
    private final AddressService addresses;

    public MeController(UserService users, AddressService addresses) {
        this.users = users;
        this.addresses = addresses;
    }

    @GetMapping
    public UserDto me(@AuthenticationPrincipal AuthPrincipal me) {
        return users.get(me.id());
    }

    @PutMapping
    public UserDto update(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody UpdateProfileRequest req) {
        return users.updateProfile(me.id(), req);
    }

    @GetMapping("/addresses")
    public List<AddressDto> addresses(@AuthenticationPrincipal AuthPrincipal me) {
        return addresses.list(me.id());
    }

    @PostMapping("/addresses")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto create(@AuthenticationPrincipal AuthPrincipal me, @Valid @RequestBody AddressRequest req) {
        return addresses.create(me.id(), req);
    }

    @PutMapping("/addresses/{id}")
    public AddressDto update(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                             @Valid @RequestBody AddressRequest req) {
        return addresses.update(me.id(), id, req);
    }

    @DeleteMapping("/addresses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        addresses.delete(me.id(), id);
    }
}
