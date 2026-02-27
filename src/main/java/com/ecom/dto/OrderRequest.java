package com.ecom.dto;

import lombok.*;

import javax.validation.constraints.NotBlank;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderRequest {

    @NotBlank(message = "Shipping street is required")
    private String shippingStreet;

    @NotBlank(message = "Shipping city is required")
    private String shippingCity;

    @NotBlank(message = "Shipping state is required")
    private String shippingState;

    @NotBlank(message = "Shipping zip code is required")
    private String shippingZipCode;

    @NotBlank(message = "Shipping country is required")
    private String shippingCountry;
}
