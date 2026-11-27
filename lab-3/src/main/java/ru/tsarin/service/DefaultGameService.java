package ru.tsarin.service;

import org.springframework.stereotype.Service;
import ru.tsarin.entity.GameEntity;
import ru.tsarin.exception.GameNotFoundException;
import ru.tsarin.repository.GameRepository;

import java.util.List;

@Service
public class DefaultGameService implements GameService {

    private static final int MAX_TITLE_LENGTH = 255;

    private final GameRepository repository;

    public DefaultGameService(GameRepository repository) {
        this.repository = repository;
    }

    @Override
    public int save(String title, double score) {
        if (title == null) {
            throw new IllegalArgumentException("Название игры не может быть null");
        }
        return repository.save(new GameEntity(title, score));
    }

    @Override
    public GameEntity findById(int id) {
        validateId(id);
        GameEntity entity = repository.findById(id);
        if (entity == null) {
            throw new GameNotFoundException("Игра с id=" + id + " не найдена");
        }
        return entity;
    }

    @Override
    public GameEntity findByField(String title) {
        if (title == null) {
            throw new IllegalArgumentException("Название игры не может быть null");
        }
        if (title.isBlank()) {
            throw new IllegalArgumentException("Название игры не может быть пустым");
        }
        if (title.length() > MAX_TITLE_LENGTH) {
            throw new IllegalArgumentException("Название игры не может быть длиннее " + MAX_TITLE_LENGTH + " символов");
        }

        GameEntity entity = repository.findByField(title);
        if (entity == null) {
            throw new GameNotFoundException("Игра с названием '" + title + "' не найдена");
        }
        return entity;
    }

    @Override
    public List<GameEntity> findAll() {
        return repository.findAll();
    }

    @Override
    public void update(GameEntity entity) {
        if (entity == null) {
            throw new IllegalArgumentException("Игра не может быть null");
        }
        if (entity.getId() == null) {
            throw new IllegalArgumentException("Для обновления игры необходимо указать id");
        }

        int id = entity.getId();
        findById(id);
        if (!repository.update(entity)) {
            throw new GameNotFoundException("Игра с id=" + id + " не найдена");
        }
    }

    @Override
    public void deleteById(int id) {
        validateId(id);
        repository.deleteById(id);
    }

    private static void validateId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("id игры должен быть положительным");
        }
    }
}
