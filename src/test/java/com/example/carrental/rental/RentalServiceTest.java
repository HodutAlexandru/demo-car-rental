package com.example.carrental.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class RentalServiceTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

    @Mock
    private RentalRepository repository;

    private RentalService service;

    @BeforeEach
    void setUp() {
        service = new RentalService(repository, clock);
    }

    @Test
    void createsReservedRental() {
        RentalRequest request = new RentalRequest(
                "Alex Hodut", "Weekend rental", "VEH-1", LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 15));
        stubPersistToReturnArgument();

        RentalResponse result = service.create(request);

        assertThat(result.renterName()).isEqualTo("Alex Hodut");
        assertThat(result.vehicleId()).isEqualTo("VEH-1");
        assertThat(result.startDate()).isEqualTo(LocalDate.of(2026, 1, 10));
        assertThat(result.endDate()).isEqualTo(LocalDate.of(2026, 1, 15));
        assertThat(result.status()).isEqualTo(RentalStatus.RESERVED);
        assertThat(result.createdAt()).isEqualTo(result.updatedAt());
    }

    @Test
    void createTranslatesVehicleOverlapConstraintViolationToConflict() {
        RentalRequest request = new RentalRequest(
                "Alex Hodut", null, "VEH-1", LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 15));
        stubPersistToThrowConflict();

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value())
                        .isEqualTo(HttpStatus.CONFLICT.value()));
    }

    @Test
    void updateTranslatesVehicleOverlapConstraintViolationToConflict() {
        UUID id = UUID.randomUUID();
        Rental rental = reservedRental(id, "VEH-1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5));
        lenient().when(repository.findById(id)).thenReturn(Optional.of(rental));
        stubPersistToThrowConflict();

        RentalRequest request = new RentalRequest(
                "Renter", null, "VEH-1", LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 15));

        assertThatThrownBy(() -> service.update(id, request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(ex -> assertThat(((ResponseStatusException) ex).getStatusCode().value())
                        .isEqualTo(HttpStatus.CONFLICT.value()));
    }

    @Test
    void cannotReturnRentalTwice() {
        UUID id = UUID.randomUUID();
        Rental rental = returnedRental(id, "VEH-1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5));
        lenient().when(repository.findById(id)).thenReturn(Optional.of(rental));

        assertThatThrownBy(() -> service.returnCar(id))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Rental is already returned");
    }

    @Test
    void cannotUpdateReturnedRental() {
        UUID id = UUID.randomUUID();
        Rental rental = returnedRental(id, "VEH-1", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5));
        lenient().when(repository.findById(id)).thenReturn(Optional.of(rental));

        assertThatThrownBy(() -> service.update(id,
                new RentalRequest("New", null, "VEH-1", LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 5))))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Returned rentals cannot be updated");
    }

    private static Rental reservedRental(UUID id, String vehicleId, LocalDate startDate, LocalDate endDate) {
        return rental(id, vehicleId, startDate, endDate, RentalStatus.RESERVED);
    }

    private static Rental returnedRental(UUID id, String vehicleId, LocalDate startDate, LocalDate endDate) {
        return rental(id, vehicleId, startDate, endDate, RentalStatus.RETURNED);
    }

    private static Rental rental(UUID id, String vehicleId, LocalDate startDate, LocalDate endDate,
                                  RentalStatus status) {
        OffsetDateTime timestamp = Instant.parse("2026-01-01T00:00:00Z").atOffset(ZoneOffset.UTC);
        return new Rental(id, "Renter", null, vehicleId, startDate, endDate, status, timestamp, timestamp);
    }

    /**
     * The service may persist via {@code save} or {@code saveAndFlush} (it needs to force an
     * immediate flush somewhere for constraint violations to surface within the request); stub
     * both so the test doesn't dictate which.
     */
    private void stubPersistToReturnArgument() {
        lenient().when(repository.save(any(Rental.class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(repository.saveAndFlush(any(Rental.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubPersistToThrowConflict() {
        DataIntegrityViolationException conflict = new DataIntegrityViolationException("overlapping reservation");
        lenient().when(repository.save(any(Rental.class))).thenThrow(conflict);
        lenient().when(repository.saveAndFlush(any(Rental.class))).thenThrow(conflict);
    }
}
