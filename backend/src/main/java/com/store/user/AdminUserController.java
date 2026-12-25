package com.store.user;

import com.store.common.AuthPrincipal;
import com.store.common.PageDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminUserController {

    public record RoleRequest(@NotNull Role role) {
    }

    public record ActiveRequest(@NotNull Boolean active) {
    }

    private final UserService users;
    private final AddressService addresses;

    public AdminUserController(UserService users, AddressService addresses) {
        this.users = users;
        this.addresses = addresses;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public PageDto<UserDto> list(@RequestParam(required = false) String q, @RequestParam(required = false) Role role,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer size) {
        return PageDto.of(users.search(q, role, PageDto.pageable(page, size, Sort.by("lastName", "firstName", "id"))));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public UserDetailDto detail(@PathVariable long id) {
        return users.detail(id);
    }

    @PatchMapping("/users/{id}/contact")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public UserDto contact(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                           @Valid @RequestBody ContactUpdateRequest req) {
        return users.correctContact(me.role(), id, req);
    }

    @GetMapping("/users/{id}/addresses")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<AddressDto> addresses(@PathVariable long id) {
        return addresses.list(id);
    }

    @PostMapping("/users/{id}/addresses")
    @PreAuthorize("hasRole('EMPLOYEE')")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto addAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                 @Valid @RequestBody AddressRequest req) {
        users.requireMayEdit(me.role(), id);
        return addresses.create(id, req);
    }

    @PutMapping("/users/{id}/addresses/{addressId}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public AddressDto updateAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                    @PathVariable long addressId, @Valid @RequestBody AddressRequest req) {
        users.requireMayEdit(me.role(), id);
        return addresses.update(id, addressId, req);
    }

    @DeleteMapping("/users/{id}/addresses/{addressId}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                              @PathVariable long addressId) {
        users.requireMayEdit(me.role(), id);
        addresses.delete(id, addressId);
    }

    @PostMapping("/employees")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto createEmployee(@Valid @RequestBody CreateEmployeeRequest req) {
        if (req.role() == Role.CUSTOMER) {
            throw new com.store.common.BadRequestException("Role must be EMPLOYEE, MANAGER or ADMIN");
        }
        return UserDto.from(users.create(req.firstName(), req.lastName(), req.email(), req.phone(), req.password(),
                req.role()));
    }

    @PatchMapping("/users/{id}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDto role(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                        @Valid @RequestBody RoleRequest req) {
        return users.changeRole(me.id(), id, req.role());
    }

    @PatchMapping("/users/{id}/active")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDto active(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                          @Valid @RequestBody ActiveRequest req) {
        return users.setActive(me.id(), id, req.active());
    }
}
