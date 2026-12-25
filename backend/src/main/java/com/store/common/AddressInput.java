package com.store.common;

import jakarta.validation.constraints.NotBlank;

/** Address without id (order snapshot). */
public record AddressInput(@NotBlank String street, @NotBlank String city, @NotBlank String postalCode,
                           @NotBlank String country) {
}
