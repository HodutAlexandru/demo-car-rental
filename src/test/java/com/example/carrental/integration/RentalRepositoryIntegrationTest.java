package com.example.carrental.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.carrental.rental.Rental;
import com.example.carrental.rental.RentalRepository;
import com.example.carrental.rental.RentalStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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

    @Autowired
    private RentalRepository repository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void persistsAndLoadsRentalThroughPostgres() {
        Rental rental = new Rental(
                UUID.randomUUID(),
                "Integration Renter",
                "Stored in Postgres",
                RentalStatus.RESERVED,
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC));

        repository.save(rental);

        assertThat(repository.findById(rental.getId())).contains(rental);
    }

    @Test
    void cannotPersistRentalWithoutRenterName() {
        Rental rental = new Rental(
                UUID.randomUUID(),
                null,
                null,
                RentalStatus.RESERVED,
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC));

        assertThatThrownBy(() -> repository.saveAndFlush(rental))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void persistsStatusAsReadableStringNotOrdinal() {
        Rental rental = new Rental(
                UUID.randomUUID(),
                "Enum Renter",
                null,
                RentalStatus.RESERVED,
                OffsetDateTime.now(ZoneOffset.UTC),
                OffsetDateTime.now(ZoneOffset.UTC));

        repository.saveAndFlush(rental);
        entityManager.clear();

        String rawStatus = (String) entityManager.createNativeQuery("select status from rentals where id = ?1")
                .setParameter(1, rental.getId())
                .getSingleResult();

        assertThat(rawStatus).isEqualTo("RESERVED");
    }
}
