package com.example.carrental.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.carrental.rental.Rental;
import com.example.carrental.rental.RentalRepository;
import com.example.carrental.rental.RentalStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest
class RentalRepositoryIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("carrentaldb")
            .withUsername("carrental")
            .withPassword("carrental");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private RentalRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndLoadsRentalThroughPostgres() {
        Rental rental = reservedRental("VEH-BASIC", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5));

        repository.save(rental);

        assertThat(repository.findById(rental.getId()))
                .get()
                .usingRecursiveComparison()
                .ignoringFields("createdAt", "updatedAt")
                .isEqualTo(rental);
    }

    @Test
    void cannotPersistRentalWithoutRenterName() {
        Rental rental = new Rental(
                UUID.randomUUID(),
                null,
                null,
                "VEH-NO-NAME",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 1, 5),
                RentalStatus.RESERVED,
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC));

        assertThatThrownBy(() -> repository.saveAndFlush(rental))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsStatusAsReadableStringNotOrdinal() {
        Rental rental = reservedRental("VEH-STATUS-STRING", LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 5));

        repository.saveAndFlush(rental);
        entityManager.clear();

        String rawStatus = (String) entityManager.createNativeQuery("select status from rentals where id = ?1")
                .setParameter(1, rental.getId())
                .getSingleResult();

        assertThat(rawStatus).isEqualTo("RESERVED");
    }

    @Test
    void rejectsOverlappingReservedRentalsForSameVehicleAtDatabaseLevel() {
        Rental first = reservedRental("VEH-100", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10));
        repository.saveAndFlush(first);

        Rental overlapping = reservedRental("VEH-100", LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 15));

        assertThatThrownBy(() -> repository.saveAndFlush(overlapping))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsBackToBackReservedRentalsForSameVehicle() {
        Rental first = reservedRental("VEH-101", LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 10));
        repository.saveAndFlush(first);

        Rental adjacent = reservedRental("VEH-101", LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 20));
        repository.saveAndFlush(adjacent);

        assertThat(repository.findById(adjacent.getId())).isPresent();
    }

    @Test
    void returnedRentalsNeverBlockNewReservationsForSameVehicle() {
        Rental returned = new Rental(UUID.randomUUID(), "Past Renter", null, "VEH-102",
                LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 31), RentalStatus.RETURNED,
                OffsetDateTime.now(ZoneOffset.UTC), OffsetDateTime.now(ZoneOffset.UTC));
        repository.saveAndFlush(returned);

        Rental newReservation = reservedRental("VEH-102", LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 20));
        repository.saveAndFlush(newReservation);

        assertThat(repository.findById(newReservation.getId())).isPresent();
    }

    @Test
    void updatingRentalToItsOwnUnchangedDatesDoesNotConflictWithItself() {
        Rental rental = reservedRental("VEH-103", LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 10));
        repository.saveAndFlush(rental);
        entityManager.clear();

        Rental reloaded = repository.findById(rental.getId()).orElseThrow();
        reloaded.update(reloaded.getRenterName(), reloaded.getNotes(), reloaded.getVehicleId(),
                reloaded.getStartDate(), reloaded.getEndDate(), OffsetDateTime.now(ZoneOffset.UTC));

        repository.saveAndFlush(reloaded);

        assertThat(repository.findById(rental.getId())).isPresent();
    }

    @Test
    void updatingRentalIntoAnotherReservedRentalsRangeIsRejectedAtDatabaseLevel() {
        Rental first = reservedRental("VEH-104", LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 10));
        Rental second = reservedRental("VEH-104", LocalDate.of(2026, 5, 20), LocalDate.of(2026, 5, 30));
        repository.saveAndFlush(first);
        repository.saveAndFlush(second);
        entityManager.clear();

        Rental reloadedSecond = repository.findById(second.getId()).orElseThrow();
        reloadedSecond.update(reloadedSecond.getRenterName(), reloadedSecond.getNotes(), "VEH-104",
                LocalDate.of(2026, 5, 5), LocalDate.of(2026, 5, 12), OffsetDateTime.now(ZoneOffset.UTC));

        assertThatThrownBy(() -> repository.saveAndFlush(reloadedSecond))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsOverlappingReservedRentalsForSameVehicleCaseInsensitively() {
        Rental first = reservedRental("VEH-CI", LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 10));
        repository.saveAndFlush(first);

        Rental overlapping = reservedRental("veh-ci", LocalDate.of(2026, 6, 5), LocalDate.of(2026, 6, 15));

        assertThatThrownBy(() -> repository.saveAndFlush(overlapping))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void preservesSubmittedVehicleIdCasingDespiteCaseInsensitiveMatching() {
        Rental rental = reservedRental("VEH-Mixed-Case", LocalDate.of(2026, 6, 20), LocalDate.of(2026, 6, 25));
        repository.saveAndFlush(rental);
        entityManager.clear();

        assertThat(repository.findById(rental.getId()).orElseThrow().getVehicleId())
                .isEqualTo("VEH-Mixed-Case");
    }

    @Test
    void updatingVehicleIdCaseAloneDoesNotConflictWithItself() {
        Rental rental = reservedRental("VEH-SELF-CASE", LocalDate.of(2026, 7, 1), LocalDate.of(2026, 7, 5));
        repository.saveAndFlush(rental);
        entityManager.clear();

        Rental reloaded = repository.findById(rental.getId()).orElseThrow();
        reloaded.update(reloaded.getRenterName(), reloaded.getNotes(), "veh-self-case",
                reloaded.getStartDate(), reloaded.getEndDate(), OffsetDateTime.now(ZoneOffset.UTC));

        repository.saveAndFlush(reloaded);
        entityManager.clear();

        assertThat(repository.findById(rental.getId()).orElseThrow().getVehicleId())
                .isEqualTo("veh-self-case");
    }

    private static Rental reservedRental(String vehicleId, LocalDate startDate, LocalDate endDate) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new Rental(UUID.randomUUID(), "Renter " + vehicleId, null, vehicleId, startDate, endDate,
                RentalStatus.RESERVED, now, now);
    }
}
