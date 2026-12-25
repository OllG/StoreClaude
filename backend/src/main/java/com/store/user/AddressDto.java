package com.store.user;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AddressDto(Long id, String label, String street, String city, String postalCode, String country,
                         @JsonProperty("isDefault") boolean isDefault) {

    public static AddressDto from(Address a) {
        return new AddressDto(a.getId(), a.getLabel(), a.getStreet(), a.getCity(), a.getPostalCode(), a.getCountry(),
                a.isDefault());
    }
}
