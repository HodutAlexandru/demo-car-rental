package com.example.carrental.rental;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RentalRequest(
        @NotBlank @Size(max = 120) String renterName,
        @Size(max = 1000) String notes) {
}
