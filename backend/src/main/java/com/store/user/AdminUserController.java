package com.store.user;

import com.store.common.AuthPrincipal;
import com.store.common.PageDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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

    public record PasswordResetRequest(@NotBlank @Size(max = 1000) String password) {
    }

    private final UserService users;
    private final AddressService addresses;

    public AdminUserController(UserService users, AddressService addresses) {
        this.users = users;
        this.addresses = addresses;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public PageDto<UserDto> list(@AuthenticationPrincipal AuthPrincipal me,
                                 @RequestParam(required = false) String q, @RequestParam(required = false) Role role,
                                 @RequestParam(required = false) Integer page,
                                 @RequestParam(required = false) Integer size) {
        return PageDto.of(users.search(me.role(), q, role, PageDto.pageable(page, size, Sort.by("lastName", "firstName", "id"))));
    }

    @GetMapping("/users/{id}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public UserDetailDto detail(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        return users.detail(me.role(), id);
    }

    @PatchMapping("/users/{id}/contact")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public UserDto contact(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                           @Valid @RequestBody ContactUpdateRequest req) {
        return users.correctContact(me.id(), me.role(), id, req);
    }

    @GetMapping("/users/{id}/addresses")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public List<AddressDto> addresses(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id) {
        return addresses.listAsStaff(me, id);
    }

    @PostMapping("/users/{id}/addresses")
    @PreAuthorize("hasRole('EMPLOYEE')")
    @ResponseStatus(HttpStatus.CREATED)
    public AddressDto addAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                 @Valid @RequestBody AddressRequest req) {
        return addresses.createAsStaff(me, id, req);
    }

    @PutMapping("/users/{id}/addresses/{addressId}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    public AddressDto updateAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                    @PathVariable long addressId, @Valid @RequestBody AddressRequest req) {
        return addresses.updateAsStaff(me, id, addressId, req);
    }

    @DeleteMapping("/users/{id}/addresses/{addressId}")
    @PreAuthorize("hasRole('EMPLOYEE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAddress(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                              @PathVariable long addressId) {
        addresses.deleteAsStaff(me, id, addressId);
    }

    @PostMapping("/employees")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto createEmployee(@AuthenticationPrincipal AuthPrincipal me,
                                  @Valid @RequestBody CreateEmployeeRequest req) {
        return users.createStaff(me.id(), req);
    }

    @PostMapping("/users/{id}/reset-password")
    @PreAuthorize("hasRole('ADMIN')")
    public UserDto resetPassword(@AuthenticationPrincipal AuthPrincipal me, @PathVariable long id,
                                 @Valid @RequestBody PasswordResetRequest req) {
        return users.resetPassword(me.id(), id, req.password());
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
