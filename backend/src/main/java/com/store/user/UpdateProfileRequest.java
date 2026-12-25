package com.store.user;

import jakarta.validation.constraints.NotBlank;

public record UpdateProfileRequest(@NotBlank String firstName, @NotBlank String lastName, String phone,
                                   ShipmentMethod preferredShipmentMethod, String lastParcelLockerCode) {
}
