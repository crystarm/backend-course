package ru.tsarin.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.tsarin.dto.GameRequestDto;
import ru.tsarin.entity.GameEntity;
import ru.tsarin.exception.RepositoryException;
import ru.tsarin.repository.GameRepository;
import tools.jackson.databind.ObjectMapper;

import java.sql.SQLException;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
        "spring.flyway.enabled=false"
})
@AutoConfigureMockMvc
class GameControllerTest {

    private static final String VALID_BODY = "{\"title\":\"Portal 2\",\"score\":9.5}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean(enforceOverride = true)
    private GameRepository repository;

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -2.5, 9.5, 12.5, Double.MAX_VALUE})
    void createsGameWithAnyFiniteScoreAndReturnsIdAndLocation(double score) throws Exception {
        GameEntity game = new GameEntity("Portal 2", score);
        when(repository.save(game)).thenReturn(42);

        MvcResult result = mockMvc.perform(post("/api/games")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GameRequestDto("Portal 2", score))))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, "/api/games/42"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertJson("{\"id\":42}", result);
        verify(repository).save(game);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void listsGamesAsJsonArray() throws Exception {
        when(repository.findAll()).thenReturn(List.of(
                new GameEntity(1, "Portal 2", 9.5),
                new GameEntity(2, "Hades", -1.0)
        ));

        MvcResult result = mockMvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertJson("""
                [{"id":1,"title":"Portal 2","score":9.5},
                 {"id":2,"title":"Hades","score":-1.0}]
                """, result);
        verify(repository).findAll();
    }

    @Test
    void returnsEmptyArrayWhenNoGamesExist() throws Exception {
        when(repository.findAll()).thenReturn(List.of());

        MvcResult result = mockMvc.perform(get("/api/games"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertJson("[]", result);
        verify(repository).findAll();
    }

    @Test
    void findsGameById() throws Exception {
        when(repository.findById(42)).thenReturn(new GameEntity(42, "Portal 2", 9.5));

        MvcResult result = mockMvc.perform(get("/api/games/42"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertJson("{\"id\":42,\"title\":\"Portal 2\",\"score\":9.5}", result);
        verify(repository).findById(42);
    }

    @Test
    void searchesByExactTitleAndReturnsSingleGame() throws Exception {
        when(repository.findByField(" Portal 2 ")).thenReturn(new GameEntity(7, " Portal 2 ", 9.5));

        MvcResult result = mockMvc.perform(get("/api/games/search").param("title", " Portal 2 "))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andReturn();

        assertJson("{\"id\":7,\"title\":\" Portal 2 \",\"score\":9.5}", result);
        verify(repository).findByField(" Portal 2 ");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void updatesGameUsingPathIdAndAcceptsMaximumTitleLength() throws Exception {
        String title = "a".repeat(255);
        GameEntity game = new GameEntity(42, title, 12.5);
        when(repository.findById(42)).thenReturn(new GameEntity(42, "Portal 2", 9.5));
        when(repository.update(game)).thenReturn(true);

        mockMvc.perform(put("/api/games/42")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new GameRequestDto(title, 12.5))))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(repository).findById(42);
        verify(repository).update(game);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void repeatedDeletesRemainNoContent() throws Exception {
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(delete("/api/games/42"))
                    .andExpect(status().isNoContent())
                    .andExpect(content().string(""));
        }

        verify(repository, times(2)).deleteById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void missingIdReturnsNotFound() throws Exception {
        expectProblem(get("/api/games/404"), HttpStatus.NOT_FOUND);

        verify(repository).findById(404);
    }

    @Test
    void unknownTitleReturnsNotFound() throws Exception {
        expectProblem(get("/api/games/search").param("title", "Unknown"), HttpStatus.NOT_FOUND);

        verify(repository).findByField("Unknown");
    }

    @Test
    void updatingMissingGameReturnsNotFound() throws Exception {
        expectProblem(put("/api/games/404")
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_BODY), HttpStatus.NOT_FOUND);

        verify(repository).findById(404);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest(name = "{0}: invalid body [{index}]")
    @MethodSource("invalidBodies")
    void rejectsInvalidBodiesWithoutCallingRepository(HttpMethod method, String body) throws Exception {
        String path = HttpMethod.POST.equals(method) ? "/api/games" : "/api/games/1";

        expectProblem(request(method, path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body), HttpStatus.BAD_REQUEST);

        verifyNoInteractions(repository);
    }

    private static Stream<Arguments> invalidBodies() {
        List<String> bodies = List.of(
                "{}",
                "{\"title\":\"Portal 2\"}",
                "{\"title\":\"Portal 2\",\"score\":null}",
                "{\"score\":9.5}",
                "{\"title\":null,\"score\":9.5}",
                "{\"title\":\"\",\"score\":9.5}",
                "{\"title\":\" \\t \",\"score\":9.5}",
                "{\"title\":\"" + "a".repeat(256) + "\",\"score\":9.5}",
                "{\"title\":\"Portal 2\",\"score\":\"not-a-number\"}",
                "{\"title\":\"Portal 2\",\"score\":{}}",
                "{\"title\":\"Portal 2\",\"score\":1e309}",
                "{\"title\":\"Portal 2\",\"score\":-1e309}",
                "{\"title\":\"Portal 2\",\"score\":\"NaN\"}",
                "{\"title\":\"Portal 2\",\"score\":\"Infinity\"}",
                "{\"title\":\"Portal 2\",\"score\":\"-Infinity\"}",
                "null",
                "[]",
                "",
                "{\"title\":"
        );
        return Stream.of(HttpMethod.POST, HttpMethod.PUT)
                .flatMap(method -> bodies.stream().map(body -> Arguments.of(method, body)));
    }

    @ParameterizedTest(name = "{0}: invalid id {1}")
    @MethodSource("invalidIds")
    void rejectsInvalidIdsWithoutCallingRepository(HttpMethod method, String id) throws Exception {
        MockHttpServletRequestBuilder builder = request(method, "/api/games/" + id);
        if (HttpMethod.PUT.equals(method)) {
            builder.contentType(MediaType.APPLICATION_JSON).content(VALID_BODY);
        }

        expectProblem(builder, HttpStatus.BAD_REQUEST);

        verifyNoInteractions(repository);
    }

    private static Stream<Arguments> invalidIds() {
        return Stream.of("0", "-1", "2147483648", "not-an-id")
                .flatMap(id -> Stream.of(HttpMethod.GET, HttpMethod.PUT, HttpMethod.DELETE)
                        .map(method -> Arguments.of(method, id)));
    }

    @ParameterizedTest
    @MethodSource("invalidSearchTitles")
    void rejectsMissingOrInvalidSearchTitleWithoutCallingRepository(String title) throws Exception {
        MockHttpServletRequestBuilder builder = get("/api/games/search");
        if (title != null) {
            builder.param("title", title);
        }

        expectProblem(builder, HttpStatus.BAD_REQUEST);

        verifyNoInteractions(repository);
    }

    private static Stream<String> invalidSearchTitles() {
        return Stream.of(null, "", " \t ", "a".repeat(256));
    }

    @Test
    void repositoryFailureReturnsGenericProblemWithoutLeakingDetails() throws Exception {
        when(repository.findAll()).thenThrow(new RepositoryException(
                "SQL failed: SELECT * FROM game; password=secret-password",
                new SQLException("Connection to jdbc:postgresql://private-host/games failed")
        ));

        MvcResult result = expectProblem(get("/api/games"), HttpStatus.INTERNAL_SERVER_ERROR)
                .andReturn();

        assertJson("""
                {
                  "title":"Internal Server Error",
                  "status":500,
                  "detail":"An internal server error occurred.",
                  "instance":"/api/games"
                }
                """, result);
        verify(repository).findAll();
    }

    @Test
    void unsupportedMethodRetainsMethodNotAllowedStatus() throws Exception {
        expectProblem(patch("/api/games/42"), HttpStatus.METHOD_NOT_ALLOWED);

        verifyNoInteractions(repository);
    }

    @Test
    void unsupportedMediaTypeRetainsUnsupportedMediaTypeStatus() throws Exception {
        expectProblem(post("/api/games").contentType(MediaType.TEXT_PLAIN).content(VALID_BODY),
                HttpStatus.UNSUPPORTED_MEDIA_TYPE);

        verifyNoInteractions(repository);
    }

    private ResultActions expectProblem(MockHttpServletRequestBuilder builder, HttpStatus expectedStatus)
            throws Exception {
        return mockMvc.perform(builder)
                .andExpect(status().is(expectedStatus.value()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                // RFC 9457 defaults an omitted type to about:blank; Spring 7 leaves it unset.
                .andExpect(jsonPath("$.type").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.title").value(expectedStatus.getReasonPhrase()))
                .andExpect(jsonPath("$.status").value(expectedStatus.value()))
                .andExpect(jsonPath("$.detail").isString())
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(result -> jsonPath("$.instance")
                        .value(result.getRequest().getRequestURI()).match(result));
    }

    private void assertJson(String expected, MvcResult result) throws Exception {
        assertEquals(objectMapper.readTree(expected),
                objectMapper.readTree(result.getResponse().getContentAsString()));
    }
}
