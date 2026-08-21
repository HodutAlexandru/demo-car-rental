package com.example.carrental.e2e;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.restassured.http.ContentType;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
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

    @BeforeAll
    static void configureRestAssured() {
        // Port is configured per test instance below.
    }

    @Test
    void createAndReturnRentalThroughHttp() {
        String id = given()
                .port(port)
                .contentType(ContentType.JSON)
                .body("""
                        {"renterName":"Alex Hodut","notes":"created through HTTP"}
                        """)
                .when()
                .post("/rentals")
                .then()
                .statusCode(201)
                .body("id", notNullValue())
                .body("status", equalTo("RESERVED"))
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
                        {"renterName":"","notes":"missing renter name"}
                        """)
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
                        {"renterName":"Nobody"}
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
                        {"renterName":"Returned Renter"}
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
                        {"renterName":"New Name"}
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
                        {"renterName":"To Delete"}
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
}
