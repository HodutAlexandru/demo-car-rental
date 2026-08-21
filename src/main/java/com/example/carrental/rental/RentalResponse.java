package com.example.carrental.rental;

import java.time.OffsetDateTime;
import java.util.UUID;

public record RentalResponse(
        UUID id,
        String renterName,
        String notes,
        RentalStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static RentalResponse from(Rental rental) {
        return new RentalResponse(
                rental.getId(),
                rental.getRenterName(),
                rental.getNotes(),
                rental.getStatus(),
                rental.getCreatedAt(),
                rental.getUpdatedAt());
    }
}
