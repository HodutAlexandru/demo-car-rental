package com.example.carrental.rental;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "rentals")
public class Rental {

    @Id
    private UUID id;

    private String renterName;

    private String notes;

    @Enumerated(EnumType.STRING)
    private RentalStatus status;

    private OffsetDateTime createdAt;

    private OffsetDateTime updatedAt;

    protected Rental() {
    }

    public Rental(UUID id, String renterName, String notes, RentalStatus status,
                  OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.renterName = renterName;
        this.notes = notes;
        this.status = status;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public UUID getId() {
        return id;
    }

    public String getRenterName() {
        return renterName;
    }

    public String getNotes() {
        return notes;
    }

    public RentalStatus getStatus() {
        return status;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void update(String renterName, String notes, OffsetDateTime updatedAt) {
        this.renterName = renterName;
        this.notes = notes;
        this.updatedAt = updatedAt;
    }

    public void returnCar(OffsetDateTime updatedAt) {
        this.status = RentalStatus.RETURNED;
        this.updatedAt = updatedAt;
    }
}
