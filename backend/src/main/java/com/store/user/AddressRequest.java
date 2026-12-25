package com.store.user;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;

public record AddressRequest(String label, @NotBlank String street, @NotBlank String city,
                             @NotBlank String postalCode, @NotBlank String country,
                             @JsonProperty("isDefault") Boolean isDefault) {
}
