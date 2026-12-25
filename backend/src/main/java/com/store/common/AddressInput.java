package com.store.common;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Address without id (order snapshot). */
public record AddressInput(@NotBlank @Size(max = 255) String street, @NotBlank @Size(max = 100) String city,
                           @NotBlank @Size(max = 20) String postalCode, @NotBlank @Size(max = 100) String country) {
}
