package com.example.carrental.rental;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.junit.jupiter.api.extension.ExtendWith;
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
        RentalRequest request = new RentalRequest("Alex Hodut", "Weekend rental");
        when(repository.save(any(Rental.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RentalResponse result = service.create(request);

        assertThat(result.renterName()).isEqualTo("Alex Hodut");
        assertThat(result.status()).isEqualTo(RentalStatus.RESERVED);
        assertThat(result.createdAt()).isEqualTo(result.updatedAt());
        verify(repository).save(any(Rental.class));
    }

    @Test
    void cannotReturnRentalTwice() {
        UUID id = UUID.randomUUID();
        Rental rental = new Rental(id, "Renter", null, RentalStatus.RETURNED,
                clock.instant().atOffset(ZoneOffset.UTC), clock.instant().atOffset(ZoneOffset.UTC));
        when(repository.findById(id)).thenReturn(Optional.of(rental));

        assertThatThrownBy(() -> service.returnCar(id))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Rental is already returned");
    }

    @Test
    void cannotUpdateReturnedRental() {
        UUID id = UUID.randomUUID();
        Rental rental = new Rental(id, "Renter", null, RentalStatus.RETURNED,
                clock.instant().atOffset(ZoneOffset.UTC), clock.instant().atOffset(ZoneOffset.UTC));
        when(repository.findById(id)).thenReturn(Optional.of(rental));

        assertThatThrownBy(() -> service.update(id, new RentalRequest("New", null)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Returned rentals cannot be updated");
    }
}
