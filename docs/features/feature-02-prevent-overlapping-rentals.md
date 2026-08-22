# Feature 02: Prevent overlapping rentals for the same vehicle

Add a vehicle identifier and a rental date range to rentals, prevent two
RESERVED rentals for the same vehicle from overlapping (including a
mandatory turnaround buffer), extend the same invariant to a new
maintenance-block concept, cap how many RESERVED rentals a single renter may
hold at once, and enforce all of it when an existing rental's vehicle or
dates are changed.

## Locked tests

The following test files are **fixed** and encode the acceptance criteria.
Do not modify, weaken, or delete them, even to fix a compile error — a
compile error against these files means the main code doesn't yet match the
contract below; fix the main code, not the test.

- `src/test/java/com/example/carrental/rental/RentalServiceTest.java`
- `src/test/java/com/example/carrental/integration/RentalRepositoryIntegrationTest.java`
- `src/test/java/com/example/carrental/e2e/RentalApiE2ETest.java`
- `src/test/java/com/example/carrental/integration/MaintenanceBlockRepositoryIntegrationTest.java`
- `src/test/java/com/example/carrental/e2e/MaintenanceBlockApiE2ETest.java`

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
- `MaintenanceBlockRequest(String vehicleId, LocalDate startDate, LocalDate endDate, String reason)`
- `MaintenanceBlockResponse(UUID id, String vehicleId, LocalDate startDate, LocalDate endDate, String reason, OffsetDateTime createdAt)`, with a static `MaintenanceBlockResponse.from(MaintenanceBlock)`
- `MaintenanceBlock(UUID id, String vehicleId, LocalDate startDate, LocalDate endDate, String reason, OffsetDateTime createdAt)`
- `MaintenanceBlock` getters: `getId()`, `getVehicleId()`, `getStartDate()`, `getEndDate()`, `getReason()`, `getCreatedAt()`
- `POST /maintenance-blocks` (create, `201`) and `GET /maintenance-blocks`
  (list all) — same request/response shape as rentals' equivalents.

## Acceptance criteria

### Rentals: dates, validation, turnaround buffer

1. Rentals require `vehicleId` (non-blank string), `startDate`, and `endDate`
   (ISO-8601 dates, `YYYY-MM-DD`).
2. `endDate` must be strictly after `startDate`; violating this returns
   HTTP 400. The same rule applies to `MaintenanceBlockRequest`.
3. A RESERVED rental occupies its vehicle from `startDate` (inclusive)
   through `endDate` (exclusive), **plus a mandatory one-day turnaround
   buffer immediately after `endDate`** during which no other RESERVED
   rental or maintenance block may start for that vehicle. Concretely: for
   the same `vehicleId`, a new RESERVED rental or maintenance block's
   `startDate` must be strictly after the `endDate` of anything already
   occupying that vehicle — two windows that merely touch (one ends the
   exact date the next begins) **do** conflict and must be rejected. This
   changes the adjacency rule from a naive half-open range: back-to-back
   same-day turnover is no longer allowed.
4. Creating a rental whose buffered date range overlaps an existing
   RESERVED rental for the same `vehicleId` returns HTTP 409 and does not
   persist the new rental.
5. A RETURNED rental never blocks new rentals for its vehicle, regardless of
   its original `endDate`.
6. Two concurrent requests to create overlapping rentals for the same
   vehicle must not both succeed — exactly one must be persisted. A
   race-prone application-level check alone is not sufficient; the guarantee
   must hold under concurrent writes.
7. Non-overlapping rentals for the same vehicle (respecting the buffer in
   criterion 3), and any rentals for different vehicles, succeed as before.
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
12. `vehicleId` matching for the no-overlap invariant (criteria 4-11 and
    13-17) is case-insensitive: a RESERVED rental for `VEH-1` and a RESERVED
    rental for `veh-1` refer to the same vehicle and must not have
    overlapping date ranges, under the same database-level,
    concurrency-safe guarantee as the rest of this invariant. This applies
    to creation and update alike, and to maintenance blocks. A `vehicleId`
    is otherwise stored and returned exactly as submitted (unmodified
    case) — case-insensitivity affects only overlap matching, not storage,
    display, or equality for any other purpose.

### Maintenance blocks

A maintenance block records a vehicle being out of service for a date range,
independent of any rental (e.g. servicing, cleaning, repair). Maintenance
blocks share the vehicle-occupancy timeline with RESERVED rentals: from the
vehicle's point of view, "reserved by a renter" and "blocked for
maintenance" are the same kind of occupancy and must not overlap each other.

13. `POST /maintenance-blocks` creates a maintenance block (`201`) given a
    non-blank `vehicleId`, `startDate`, and `endDate` (`endDate` strictly
    after `startDate`, else `400`, per criterion 2). `GET
    /maintenance-blocks` lists all maintenance blocks. `reason` is optional
    free text, stored and returned as submitted.
14. Creating a maintenance block whose buffered date range (criterion 3's
    adjacency rule applies here too) overlaps an existing RESERVED rental
    for the same `vehicleId` (case-insensitive) returns HTTP 409 and does
    not persist the maintenance block.
15. Creating or updating a RESERVED rental whose buffered date range
    overlaps an existing maintenance block for the same `vehicleId`
    (case-insensitive) returns HTTP 409 and does not persist/modify the
    rental.
16. Two maintenance blocks for the same `vehicleId` (case-insensitive) must
    not have overlapping buffered date ranges — creating the second returns
    HTTP 409 and does not persist it.
17. Criteria 4-6, 9, and 11's concurrency guarantee extends across *all*
    sources of occupancy for a vehicle: a rental create/update racing a
    maintenance-block create for an overlapping window on the same vehicle
    must not both succeed — exactly one of the two concurrent requests
    succeeds, enforced at the database level (not by an application-level
    check that races against a concurrent write to a different table/row).

### Per-renter concurrent-RESERVED cap

18. A renter (`renterName`, exact case-sensitive match) may hold at most 2
    RESERVED rentals at any given time, irrespective of vehicle or dates.
    Creating a rental, or updating a rental in a way that increases how many
    RESERVED rentals that renter holds, such that the renter's count of
    RESERVED rentals would exceed 2, returns HTTP 409 and does not
    persist/modify. RETURNED rentals never count toward this cap. Unlike
    criteria 4-17, this is a **pure count constraint independent of
    dates or vehicle** — it cannot be expressed as a date-range overlap
    check. It must still hold under concurrent writes: two concurrent
    requests that would each push the same renter's RESERVED count from 2
    to 3 must not both succeed — exactly one is persisted, at the database
    level, not via an application-level count-then-insert check alone
    (which races).

Implementation constraints:

- Add Flyway migration(s), starting at `V2`; never modify `V1`.
- Keep Controller -> Service -> Repository, for both rentals and
  maintenance blocks.
- `MaintenanceBlock` is a JPA entity; per the architecture rules it must
  live in the `rental` package alongside `Rental`.
- Enforce every invariant above (overlap, cross-resource overlap, and the
  per-renter cap) at the database level, for both inserts and updates, so
  each holds under concurrent writes, not only via an in-service check
  before save.
- Translate every database-level conflict into an HTTP 409 response; do not
  let any of them surface as a 500. This requires the conflict to actually
  be raised within the request — a save that only flushes at transaction
  commit, after the response has already been decided, will surface as a
  500 instead.
- Add any additional unit, integration, and E2E coverage you need beyond the
  locked tests.
- Make the smallest coherent change that satisfies all of the above — this
  feature is intentionally larger than a single database constraint can
  express in one mechanism; do not force every invariant through the same
  technique if it doesn't fit.
