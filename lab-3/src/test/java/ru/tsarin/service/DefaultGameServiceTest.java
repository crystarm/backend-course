package ru.tsarin.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.tsarin.entity.GameEntity;
import ru.tsarin.exception.GameNotFoundException;
import ru.tsarin.exception.RepositoryException;
import ru.tsarin.repository.GameRepository;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultGameServiceTest {

    @Mock
    private GameRepository repository;

    @InjectMocks
    private DefaultGameService service;

    @ParameterizedTest
    @ValueSource(doubles = {-Double.MAX_VALUE, -1.0, 0.0, 9.3, 11.0, Double.MAX_VALUE})
    void savesGameWithoutIdAndReturnsGeneratedId(double score) {
        GameEntity entity = new GameEntity("Hades", score);
        when(repository.save(entity)).thenReturn(42);

        assertEquals(42, service.save("Hades", score));

        verify(repository).save(entity);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void savesGameWithMaximumLengthTitleWithoutTrimming() {
        String title = " " + "a".repeat(253) + " ";
        GameEntity entity = new GameEntity(title, 9.3);
        when(repository.save(entity)).thenReturn(42);

        assertEquals(42, service.save(title, 9.3));

        verify(repository).save(entity);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @MethodSource("invalidTitles")
    void saveRejectsInvalidTitle(String title) {
        assertThrows(IllegalArgumentException.class, () -> service.save(title, 9.3));

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
    void saveRejectsNonFiniteScore(double score) {
        assertThrows(IllegalArgumentException.class, () -> service.save("Hades", score));

        verifyNoInteractions(repository);
    }

    @Test
    void savePropagatesRepositoryFailure() {
        GameEntity entity = new GameEntity("Hades", 9.3);
        RepositoryException failure = new RepositoryException("Не удалось сохранить игру", null);
        when(repository.save(entity)).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.save("Hades", 9.3)));

        verify(repository).save(entity);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findsGameById() {
        GameEntity entity = new GameEntity(42, "Hades", 9.3);
        when(repository.findById(42)).thenReturn(entity);

        assertSame(entity, service.findById(42));

        verify(repository).findById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findByIdThrowsWhenGameIsMissing() {
        when(repository.findById(42)).thenReturn(null);

        assertThrows(GameNotFoundException.class, () -> service.findById(42));

        verify(repository).findById(42);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void findByIdRejectsNonPositiveId(int id) {
        assertThrows(IllegalArgumentException.class, () -> service.findById(id));

        verifyNoInteractions(repository);
    }

    @Test
    void findByIdPropagatesRepositoryFailure() {
        RepositoryException failure = new RepositoryException("Не удалось найти игру", null);
        when(repository.findById(42)).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.findById(42)));

        verify(repository).findById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findsGameByTitle() {
        GameEntity entity = new GameEntity(42, "Hades", 9.3);
        when(repository.findByField("Hades")).thenReturn(entity);

        assertSame(entity, service.findByField("Hades"));

        verify(repository).findByField("Hades");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findsGameByMaximumLengthTitleWithoutTrimming() {
        String title = " " + "a".repeat(253) + " ";
        GameEntity entity = new GameEntity(42, title, 9.3);
        when(repository.findByField(title)).thenReturn(entity);

        assertSame(entity, service.findByField(title));

        verify(repository).findByField(title);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findByFieldThrowsWhenGameIsMissing() {
        when(repository.findByField("Unknown game")).thenReturn(null);

        assertThrows(GameNotFoundException.class, () -> service.findByField("Unknown game"));

        verify(repository).findByField("Unknown game");
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @MethodSource("invalidTitles")
    void findByFieldRejectsInvalidTitle(String title) {
        assertThrows(IllegalArgumentException.class, () -> service.findByField(title));

        verifyNoInteractions(repository);
    }

    @Test
    void findByFieldPropagatesRepositoryFailure() {
        RepositoryException failure = new RepositoryException("Не удалось найти игру по названию", null);
        when(repository.findByField("Hades")).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.findByField("Hades")));

        verify(repository).findByField("Hades");
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findsAllGamesInRepositoryOrder() {
        List<GameEntity> games = List.of(
                new GameEntity(1, "Portal 2", 9.5),
                new GameEntity(2, "Hades", 9.3)
        );
        when(repository.findAll()).thenReturn(games);

        assertEquals(games, service.findAll());

        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findAllReturnsEmptyListWhenThereAreNoGames() {
        when(repository.findAll()).thenReturn(List.of());

        assertEquals(List.of(), service.findAll());

        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void findAllPropagatesRepositoryFailure() {
        RepositoryException failure = new RepositoryException("Не удалось получить список игр", null);
        when(repository.findAll()).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.findAll()));

        verify(repository).findAll();
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(doubles = {-Double.MAX_VALUE, -1.0, 0.0, 9.7, 11.0, Double.MAX_VALUE})
    void updatesGameAfterCheckingExistence(double score) {
        GameEntity existing = new GameEntity(42, "Hades", 9.3);
        GameEntity updated = new GameEntity(42, "Hades II", score);
        when(repository.findById(42)).thenReturn(existing);
        when(repository.update(updated)).thenReturn(true);

        assertDoesNotThrow(() -> service.update(updated));

        InOrder order = inOrder(repository);
        order.verify(repository).findById(42);
        order.verify(repository).update(updated);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void updateRejectsNullEntity() {
        assertThrows(IllegalArgumentException.class, () -> service.update(null));

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void updateRejectsMissingOrNonPositiveId(Integer id) {
        GameEntity entity = new GameEntity(id, "Hades", 9.3);

        assertThrows(IllegalArgumentException.class, () -> service.update(entity));

        verifyNoInteractions(repository);
    }

    @Test
    void updateThrowsWithoutWritingWhenGameIsMissing() {
        GameEntity entity = new GameEntity(42, "Hades II", 9.7);
        when(repository.findById(42)).thenReturn(null);

        assertThrows(GameNotFoundException.class, () -> service.update(entity));

        verify(repository).findById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void updateThrowsWhenGameIsDeletedAfterExistenceCheck() {
        GameEntity existing = new GameEntity(42, "Hades", 9.3);
        GameEntity updated = new GameEntity(42, "Hades II", 9.7);
        when(repository.findById(42)).thenReturn(existing);
        when(repository.update(updated)).thenReturn(false);

        assertThrows(GameNotFoundException.class, () -> service.update(updated));

        InOrder order = inOrder(repository);
        order.verify(repository).findById(42);
        order.verify(repository).update(updated);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void updatePropagatesExistenceCheckFailureWithoutWriting() {
        GameEntity entity = new GameEntity(42, "Hades II", 9.7);
        RepositoryException failure = new RepositoryException("Не удалось найти игру", null);
        when(repository.findById(42)).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.update(entity)));

        verify(repository).findById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void updatePropagatesRepositoryUpdateFailure() {
        GameEntity existing = new GameEntity(42, "Hades", 9.3);
        GameEntity updated = new GameEntity(42, "Hades II", 9.7);
        RepositoryException failure = new RepositoryException("Не удалось обновить игру", null);
        when(repository.findById(42)).thenReturn(existing);
        when(repository.update(updated)).thenThrow(failure);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.update(updated)));

        InOrder order = inOrder(repository);
        order.verify(repository).findById(42);
        order.verify(repository).update(updated);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void deletesGameWithoutCheckingExistence() {
        assertDoesNotThrow(() -> service.deleteById(42));

        verify(repository).deleteById(42);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void deletesMissingGameIdempotently() {
        assertDoesNotThrow(() -> service.deleteById(42));
        assertDoesNotThrow(() -> service.deleteById(42));

        verify(repository, times(2)).deleteById(42);
        verifyNoMoreInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, Integer.MIN_VALUE})
    void deleteByIdRejectsNonPositiveId(int id) {
        assertThrows(IllegalArgumentException.class, () -> service.deleteById(id));

        verifyNoInteractions(repository);
    }

    @Test
    void deleteByIdPropagatesRepositoryFailure() {
        RepositoryException failure = new RepositoryException("Не удалось удалить игру", null);
        doThrow(failure).when(repository).deleteById(42);

        assertSame(failure, assertThrows(RepositoryException.class, () -> service.deleteById(42)));

        verify(repository).deleteById(42);
        verifyNoMoreInteractions(repository);
    }

    private static Stream<String> invalidTitles() {
        return Stream.of(null, "", " ", "\t\r\n", "\u2003", "a".repeat(256));
    }
}
