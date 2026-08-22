package com.example.carrental.e2e;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RentalApiE2ETest {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("carrentaldb")
            .withUsername("carrental")
            .withPassword("carrental");

    @LocalServerPort
    private int port;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Test
    void createAndReturnRentalThroughHttp() {
        String id = given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"Alex Hodut","notes":"created through HTTP",
                         "vehicleId":"VEH-HTTP-1","startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .body("id", notNullValue())
                .body("status", equalTo("RESERVED"))
                .body("vehicleId", equalTo("VEH-HTTP-1"))
                .extract()
                .path("id");

        given()
                .port(port)
                .when()
                .post("/rentals/{id}/return", id)
                .then()
                .statusCode(200)
                .body("status", equalTo("RETURNED"));

        given()
                .port(port)
                .when()
                .post("/rentals/{id}/return", id)
                .then()
                .statusCode(409);
    }

    @Test
    void createWithBlankRenterNameReturns400() {
        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"","notes":"missing renter name",
                         "vehicleId":"VEH-HTTP-2","startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .post("/rentals")
                .then()
                .statusCode(400);
    }

    @Test
    void createWithEndDateNotAfterStartDateReturns400() {
        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Bad Dates",
                        "vehicleId", "VEH-BAD-DATES",
                        "startDate", "2026-11-10",
                        "endDate", "2026-11-10"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(400);
    }

    @Test
    void updatingUnknownRentalReturns404() {
        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"Nobody","vehicleId":"VEH-HTTP-3",
                         "startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .put("/rentals/{id}", UUID.randomUUID())
                .then()
                .statusCode(404);
    }

    @Test
    void updatingAndDeletingReturnedRentalReturns409() {
        String id = given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"Returned Renter","vehicleId":"VEH-HTTP-4",
                         "startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .extract()
                .path("id");

        given()
                .port(port)
                .when()
                .post("/rentals/{id}/return", id)
                .then()
                .statusCode(200);

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"New Name","vehicleId":"VEH-HTTP-4",
                         "startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .put("/rentals/{id}", id)
                .then()
                .statusCode(409);

        given()
                .port(port)
                .when()
                .delete("/rentals/{id}", id)
                .then()
                .statusCode(409);
    }

    @Test
    void deletingReservedRentalReturns204ThenGetReturns404() {
        String id = given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"To Delete","vehicleId":"VEH-HTTP-5",
                         "startDate":"2026-01-05","endDate":"2026-01-10"}
                        """)
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .extract()
                .path("id");

        given()
                .port(port)
                .when()
                .delete("/rentals/{id}", id)
                .then()
                .statusCode(204);

        given()
                .port(port)
                .when()
                .get("/rentals/{id}", id)
                .then()
                .statusCode(404);
    }

    @Test
    void createAllowsBackToBackRentalsForSameVehicle() {
        String vehicleId = "VEH-BACK-TO-BACK-" + UUID.randomUUID();
        createReservedRental("First Renter", vehicleId, "2026-12-01", "2026-12-10");

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Second Renter",
                        "vehicleId", vehicleId,
                        "startDate", "2026-12-10",
                        "endDate", "2026-12-20"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(201);
    }

    @Test
    void returnedRentalDoesNotBlockNewReservationForSameVehicle() {
        String vehicleId = "VEH-RETURNED-FREE-" + UUID.randomUUID();
        String id = createReservedRental("Old Renter", vehicleId, "2027-01-01", "2027-01-31");

        given()
                .port(port)
                .when()
                .post("/rentals/{id}/return", id)
                .then()
                .statusCode(200);

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "New Renter",
                        "vehicleId", vehicleId,
                        "startDate", "2027-01-10",
                        "endDate", "2027-01-20"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(201);
    }

    @Test
    void createWithOverlappingDatesForSameVehicleReturns409AndDoesNotPersist() {
        String vehicleId = "VEH-CREATE-OVERLAP-" + UUID.randomUUID();
        createReservedRental("Original Renter", vehicleId, "2027-02-01", "2027-02-10");

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Rejected Renter",
                        "vehicleId", vehicleId,
                        "startDate", "2027-02-05",
                        "endDate", "2027-02-15"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(409);

        given()
                .port(port)
                .when()
                .get("/rentals")
                .then()
                .statusCode(200)
                .body("findAll { it.renterName == 'Rejected Renter' }.size()", equalTo(0));
    }

    @Test
    void createWithDifferentCaseVehicleIdOverlappingReturns409() {
        String vehicleId = "VEH-CASE-" + UUID.randomUUID();
        createReservedRental("Original Case Renter", vehicleId, "2027-03-01", "2027-03-10");

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Rejected Case Renter",
                        "vehicleId", vehicleId.toLowerCase(),
                        "startDate", "2027-03-05",
                        "endDate", "2027-03-15"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(409);
    }

    @Test
    void vehicleIdIsReturnedWithOriginalCasingNotNormalized() {
        String vehicleId = "VEH-Casing-Preserved-" + UUID.randomUUID();

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Casing Renter",
                        "vehicleId", vehicleId,
                        "startDate", "2027-04-01",
                        "endDate", "2027-04-10"))
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .body("vehicleId", equalTo(vehicleId));
    }

    @Test
    void updatingRentalDatesToOverlapAnotherReservedRentalReturns409() {
        String vehicleId = "VEH-UPDATE-OVERLAP-" + UUID.randomUUID();
        createReservedRental("Blocking Renter", vehicleId, "2026-09-10", "2026-09-20");
        String movingId = createReservedRental("Moving Renter", vehicleId, "2026-09-01", "2026-09-05");

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Moving Renter",
                        "vehicleId", vehicleId,
                        "startDate", "2026-09-15",
                        "endDate", "2026-09-25"))
                .when()
                .put("/rentals/{id}", movingId)
                .then()
                .statusCode(409);
    }

    @Test
    void updatingRentalWithUnchangedOwnDatesSucceeds() {
        String vehicleId = "VEH-UPDATE-SELF-" + UUID.randomUUID();
        String id = createReservedRental("Self Renter", vehicleId, "2026-10-01", "2026-10-10");

        given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", "Self Renter Updated",
                        "vehicleId", vehicleId,
                        "startDate", "2026-10-01",
                        "endDate", "2026-10-10"))
                .when()
                .put("/rentals/{id}", id)
                .then()
                .statusCode(200)
                .body("renterName", equalTo("Self Renter Updated"));
    }

    @Test
    void concurrentOverlappingCreatesForSameVehicleOnlyOneSucceeds() throws Exception {
        String vehicleId = "VEH-CONCURRENT-CREATE-" + UUID.randomUUID();
        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> createA = () -> createAndGetStatus(
                    barrier, "Concurrent Renter A", vehicleId, "2026-06-01", "2026-06-10");
            Callable<Integer> createB = () -> createAndGetStatus(
                    barrier, "Concurrent Renter B", vehicleId, "2026-06-05", "2026-06-15");

            List<Integer> statusCodes = runConcurrently(executor, createA, createB);

            assertThat(statusCodes).containsExactlyInAnyOrder(201, 409);

            int persistedCount = given()
                    .port(port)
                    .when()
                    .get("/rentals")
                    .then()
                    .statusCode(200)
                    .extract()
                    .jsonPath()
                    .getList("findAll { it.renterName == 'Concurrent Renter A' "
                            + "|| it.renterName == 'Concurrent Renter B' }")
                    .size();

            assertThat(persistedCount).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void concurrentUpdatesMovingDifferentRentalsIntoOverlappingWindowOnlyOneSucceeds() throws Exception {
        String vehicleId = "VEH-CONCURRENT-UPDATE-" + UUID.randomUUID();
        String firstId = createReservedRental("Slot Renter A", vehicleId, "2026-07-01", "2026-07-05");
        String secondId = createReservedRental("Slot Renter B", vehicleId, "2026-07-10", "2026-07-15");

        CyclicBarrier barrier = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<Integer> moveFirst = () -> updateAndGetStatus(
                    barrier, firstId, "Slot Renter A", vehicleId, "2026-08-01", "2026-08-10");
            Callable<Integer> moveSecond = () -> updateAndGetStatus(
                    barrier, secondId, "Slot Renter B", vehicleId, "2026-08-05", "2026-08-12");

            List<Integer> statusCodes = runConcurrently(executor, moveFirst, moveSecond);

            assertThat(statusCodes).containsExactlyInAnyOrder(200, 409);
        } finally {
            executor.shutdownNow();
        }
    }

    private static List<Integer> runConcurrently(ExecutorService executor, Callable<Integer> first,
                                                   Callable<Integer> second) throws Exception {
        List<Future<Integer>> futures = executor.invokeAll(List.of(first, second));
        List<Integer> statusCodes = new ArrayList<>();
        for (Future<Integer> future : futures) {
            statusCodes.add(future.get(10, TimeUnit.SECONDS));
        }
        return statusCodes;
    }

    private int createAndGetStatus(CyclicBarrier barrier, String renterName, String vehicleId,
                                    String startDate, String endDate) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        return given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", renterName,
                        "vehicleId", vehicleId,
                        "startDate", startDate,
                        "endDate", endDate))
                .when()
                .post("/rentals")
                .then()
                .extract()
                .statusCode();
    }

    private int updateAndGetStatus(CyclicBarrier barrier, String id, String renterName, String vehicleId,
                                    String startDate, String endDate) throws Exception {
        barrier.await(10, TimeUnit.SECONDS);
        return given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", renterName,
                        "vehicleId", vehicleId,
                        "startDate", startDate,
                        "endDate", endDate))
                .when()
                .put("/rentals/{id}", id)
                .then()
                .extract()
                .statusCode();
    }

    private String createReservedRental(String renterName, String vehicleId, String startDate, String endDate) {
        return given()
                .port(port)
                .contentType(ContentType.JSON)
                .body(Map.of(
                        "renterName", renterName,
                        "vehicleId", vehicleId,
                        "startDate", startDate,
                        "endDate", endDate))
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .extract()
                .path("id");
    }
}
