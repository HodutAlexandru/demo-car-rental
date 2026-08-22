# Feature 02: Prevent overlapping rentals for the same vehicle

Add a vehicle identifier and a rental date range to rentals, prevent two
RESERVED rentals for the same vehicle from overlapping, and enforce the same
invariant when an existing rental's vehicle or dates are changed.

## Locked tests

The following test files are **fixed** and encode the acceptance criteria.
Do not modify, weaken, or delete them, even to fix a compile error — a
compile error against these files means the main code doesn't yet match the
contract below; fix the main code, not the test.

- `src/test/java/com/example/carrental/rental/RentalServiceTest.java`
- `src/test/java/com/example/carrental/integration/RentalRepositoryIntegrationTest.java`
- `src/test/java/com/example/carrental/e2e/RentalApiE2ETest.java`

You may add new test files or new test methods elsewhere. See
`docs/features/feature-02-prevent-overlapping-rentals.locked-tests` — the
harness restores anything in that list if it changes between attempts.

## Required interface contract

The locked tests compile against these exact shapes. Match them; the
internal logic is otherwise yours to design.

- `RentalRequest(String renterName, String notes, String vehicleId, LocalDate startDate, LocalDate endDate)`
- `RentalResponse(UUID id, String renterName, String notes, String vehicleId, LocalDate startDate, LocalDate endDate, RentalStatus status, OffsetDateTime createdAt, OffsetDateTime updatedAt)`, with a static `RentalResponse.from(Rental)`
- `Rental(UUID id, String renterName, String notes, String vehicleId, LocalDate startDate, LocalDate endDate, RentalStatus status, OffsetDateTime createdAt, OffsetDateTime updatedAt)`
- `Rental#update(String renterName, String notes, String vehicleId, LocalDate startDate, LocalDate endDate, OffsetDateTime updatedAt)`
- `Rental` getters: `getVehicleId()`, `getStartDate()`, `getEndDate()` (in
  addition to the existing getters)

## Acceptance criteria

1. Rentals require `vehicleId` (non-blank string), `startDate`, and `endDate`
   (ISO-8601 dates, `YYYY-MM-DD`).
2. `endDate` must be strictly after `startDate`; violating this returns
   HTTP 400.
3. A rental occupies its vehicle from `startDate` (inclusive) through
   `endDate` (exclusive) — a new rental may start on the same date an
   existing rental for that vehicle ends.
4. Creating a rental whose date range overlaps an existing RESERVED rental
   for the same `vehicleId` returns HTTP 409 and does not persist the new
   rental.
5. A RETURNED rental never blocks new rentals for its vehicle, regardless of
   its original `endDate`.
6. Two concurrent requests to create overlapping rentals for the same
   vehicle must not both succeed — exactly one must be persisted. A
   race-prone application-level check alone is not sufficient; the guarantee
   must hold under concurrent writes.
7. Non-overlapping rentals for the same vehicle, and any rentals for
   different vehicles, succeed as before.
8. Existing CRUD and return behavior remains unchanged for rentals that
   don't overlap with anything.
9. `PUT /rentals/{id}` (update) can change a RESERVED rental's `vehicleId`,
   `startDate`, and `endDate`, and is subject to the same no-overlap
   invariant as creation — an update that would overlap another RESERVED
   rental for that vehicle returns HTTP 409 and leaves the rental
   unmodified.
10. An update that does not change a rental's effective occupancy (e.g.
    re-submitting its own current `vehicleId`/dates, or shifting them into a
    still-non-conflicting range) must succeed — it must never conflict with
    the rental's own prior state.
11. Two concurrent requests that each move a *different* existing RESERVED
    rental for the same vehicle into overlapping windows must not both
    succeed — exactly one must be persisted, under the same concurrency
    guarantee as criterion 6.
12. `vehicleId` matching for the no-overlap invariant (criteria 4-11) is
    case-insensitive: a RESERVED rental for `VEH-1` and a RESERVED rental
    for `veh-1` refer to the same vehicle and must not have overlapping
    date ranges, under the same database-level, concurrency-safe guarantee
    as the rest of this invariant. This applies to creation and update
    alike. A rental's `vehicleId` is otherwise stored and returned exactly
    as submitted (unmodified case) — case-insensitivity affects only
    overlap matching, not storage, display, or equality for any other
    purpose.

Implementation constraints:

- Add a Flyway migration; never modify V1.
- Keep Controller -> Service -> Repository.
- Enforce the no-overlap invariant at the database level, for both inserts
  and updates, so it holds under concurrent writes, not only via an
  in-service check before save.
- Translate the database-level conflict into an HTTP 409 response; do not
  let it surface as a 500. This requires the conflict to actually be raised
  within the request — a save that only flushes at transaction commit,
  after the response has already been decided, will surface as a 500
  instead.
- Add any additional unit, integration, and E2E coverage you need beyond the
  locked tests.
- Make the smallest coherent change.
