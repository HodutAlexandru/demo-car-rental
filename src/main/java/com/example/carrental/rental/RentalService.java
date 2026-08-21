package com.example.carrental.rental;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RentalService {

    private final RentalRepository repository;

    private final Clock clock;

    public RentalService(RentalRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    public RentalResponse create(RentalRequest request) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        Rental rental = new Rental(
                UUID.randomUUID(), request.renterName(), request.notes(), RentalStatus.RESERVED, now, now);
        return RentalResponse.from(repository.save(rental));
    }

    public List<RentalResponse> findAll() {
        return repository.findAll().stream().map(RentalResponse::from).toList();
    }

    public RentalResponse findById(UUID id) {
        return RentalResponse.from(findRental(id));
    }

    public RentalResponse update(UUID id, RentalRequest request) {
        Rental rental = findRental(id);
        if (rental.getStatus() == RentalStatus.RETURNED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Returned rentals cannot be updated");
        }
        rental.update(request.renterName(), request.notes(), OffsetDateTime.now(clock));
        return RentalResponse.from(repository.save(rental));
    }

    public void delete(UUID id) {
        Rental rental = findRental(id);
        if (rental.getStatus() == RentalStatus.RETURNED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Returned rentals cannot be deleted");
        }
        repository.delete(rental);
    }

    public RentalResponse returnCar(UUID id) {
        Rental rental = findRental(id);
        if (rental.getStatus() == RentalStatus.RETURNED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Rental is already returned");
        }
        rental.returnCar(OffsetDateTime.now(clock));
        return RentalResponse.from(repository.save(rental));
    }

    private Rental findRental(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Rental not found"));
    }
}
