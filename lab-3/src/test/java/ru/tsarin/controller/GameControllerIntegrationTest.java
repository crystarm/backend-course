package ru.tsarin.controller;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import ru.tsarin.dto.GameRequestDto;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Testcontainers(disabledWithoutDocker = true)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class GameControllerIntegrationTest {

    private static final String API_PATH = "/api/games";

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine")
            .withDatabaseName("game_test_database")
            .withUsername("game_test_app")
            .withPassword("game_test_password");

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private Flyway flyway;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("server.address", () -> "127.0.0.1");
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.hikari.schema", () -> "game_test_catalog");
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "2");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
        registry.add("spring.flyway.schemas", () -> "game_test_catalog");
        registry.add("spring.flyway.default-schema", () -> "game_test_catalog");
    }

    @BeforeEach
    void clearTable() throws SQLException {
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE game RESTART IDENTITY");
        }
    }

    @Test
    void supportsFullCrudOverHttp() throws Exception {
        int id = createGame("Disco Elysium", 9.6);
        String path = API_PATH + "/" + id;

        assertGame(send("GET", path, null), id, "Disco Elysium", 9.6);
        assertGame(search("Disco Elysium"), id, "Disco Elysium", 9.6);

        HttpResponse<String> update = send("PUT", path, gameJson("Disco Elysium: The Final Cut", 9.8));
        assertEquals(204, update.statusCode());
        assertEquals("", update.body());
        assertGame(send("GET", path, null), id, "Disco Elysium: The Final Cut", 9.8);
        assertProblem(search("Disco Elysium"), 404);

        HttpResponse<String> list = send("GET", API_PATH, null);
        assertEquals(200, list.statusCode());
        JsonNode games = objectMapper.readTree(list.body());
        assertEquals(1, games.size());
        assertEquals(id, games.get(0).get("id").asInt());
        assertEquals("Disco Elysium: The Final Cut", games.get(0).get("title").asString());

        for (int attempt = 0; attempt < 2; attempt++) {
            HttpResponse<String> delete = send("DELETE", path, null);
            assertEquals(204, delete.statusCode());
            assertEquals("", delete.body());
        }
        assertProblem(send("GET", path, null), 404);
        assertProblem(search("Disco Elysium: The Final Cut"), 404);
        assertEquals("[]", send("GET", API_PATH, null).body());
    }

    @Test
    void returnsEmptyListAndNotFoundForMissingGames() throws Exception {
        HttpResponse<String> list = send("GET", API_PATH, null);
        assertEquals(200, list.statusCode());
        assertEquals("[]", list.body());

        assertProblem(send("GET", API_PATH + "/123", null), 404);
        assertProblem(search("Unknown game"), 404);
        assertProblem(send("PUT", API_PATH + "/123", gameJson("Missing", 1.0)), 404);
        assertEquals("[]", send("GET", API_PATH, null).body());
    }

    @Test
    void findsFirstExactTitleAndListsInIdOrder() throws Exception {
        int firstId = createGame("Portal 2", 9.5);
        int secondId = createGame("Portal 2", 9.7);
        int thirdId = createGame("Portal", 9.0);

        assertGame(search("Portal 2"), firstId, "Portal 2", 9.5);
        assertGame(search("Portal"), thirdId, "Portal", 9.0);
        assertProblem(search("portal 2"), 404);

        HttpResponse<String> list = send("GET", API_PATH, null);
        assertEquals(200, list.statusCode());
        JsonNode games = objectMapper.readTree(list.body());
        assertEquals(3, games.size());
        assertEquals(firstId, games.get(0).get("id").asInt());
        assertEquals(secondId, games.get(1).get("id").asInt());
        assertEquals(thirdId, games.get(2).get("id").asInt());
    }

    @Test
    void treatsSqlLikeTitleAsDataAndPreservesUnicode() throws Exception {
        String title = "Игра '); DROP TABLE game; --";
        int id = createGame(title, -2.5);

        assertGame(search(title), id, title, -2.5);
        assertProblem(search("' OR '1'='1"), 404);
        int nextId = createGame("Hades", 12.5);
        assertTrue(nextId > id);
        assertGame(send("GET", API_PATH + "/" + nextId, null), nextId, "Hades", 12.5);
    }

    @Test
    void rejectsInvalidRequestsWithoutChangingDatabase() throws Exception {
        int id = createGame("Hades", 9.3);

        assertProblem(send("POST", API_PATH, "{\"title\":\"Missing score\"}"), 400);
        assertProblem(send("POST", API_PATH, gameJson(" ", 9.3)), 400);
        assertProblem(send("POST", API_PATH, "{\"title\":\"Hades\",\"score\":1e309}"), 400);
        assertProblem(send("PUT", API_PATH + "/" + id, "{\"title\":null,\"score\":1}"), 400);
        assertProblem(send("GET", API_PATH + "/0", null), 400);
        assertProblem(send("GET", API_PATH + "/search", null), 400);

        assertGame(send("GET", API_PATH + "/" + id, null), id, "Hades", 9.3);
        assertEquals(1, objectMapper.readTree(send("GET", API_PATH, null).body()).size());
    }

    @Test
    void repeatedMigrationPreservesExistingData() throws Exception {
        int id = createGame("Hades", 9.3);

        assertEquals(0, flyway.migrate().migrationsExecuted);
        assertGame(send("GET", API_PATH + "/" + id, null), id, "Hades", 9.3);
    }

    private int createGame(String title, double score) throws Exception {
        HttpResponse<String> response = send("POST", API_PATH, gameJson(title, score));
        assertEquals(201, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        int id = objectMapper.readTree(response.body()).get("id").asInt();
        assertTrue(id > 0);
        assertEquals(API_PATH + "/" + id, response.headers().firstValue("Location").orElseThrow());
        return id;
    }

    private HttpResponse<String> search(String title) throws Exception {
        return send("GET", API_PATH + "/search?title=" + URLEncoder.encode(title, StandardCharsets.UTF_8), null);
    }

    private String gameJson(String title, double score) {
        return objectMapper.writeValueAsString(new GameRequestDto(title, score));
    }

    private HttpResponse<String> send(String method, String path, String body) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(10));
        if (body == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            request.header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(body));
        }
        try (HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        }
    }

    private void assertGame(HttpResponse<String> response, int id, String title, double score) {
        assertEquals(200, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        JsonNode game = objectMapper.readTree(response.body());
        assertEquals(id, game.get("id").asInt());
        assertEquals(title, game.get("title").asString());
        assertEquals(score, game.get("score").asDouble());
    }

    private void assertProblem(HttpResponse<String> response, int expectedStatus) {
        assertEquals(expectedStatus, response.statusCode(), response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElse("")
                .startsWith("application/problem+json"));
        JsonNode problem = objectMapper.readTree(response.body());
        assertEquals(expectedStatus, problem.get("status").asInt());
        assertTrue(problem.get("detail").asString().length() > 0);
    }
}
