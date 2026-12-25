package com.store.user;

import java.time.Instant;

public record UserDto(Long id, String email, String firstName, String lastName, String phone, Role role,
                      boolean active, ShipmentMethod preferredShipmentMethod, String lastParcelLockerCode,
                      Instant createdAt, boolean mustChangePassword) {

    public static UserDto from(User u) {
        return new UserDto(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName(), u.getPhone(), u.getRole(),
                u.isActive(), u.getPreferredShipmentMethod(), u.getLastParcelLockerCode(), u.getCreatedAt(),
                u.isMustChangePassword());
    }
}
