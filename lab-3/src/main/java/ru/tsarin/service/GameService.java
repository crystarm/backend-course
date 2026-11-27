package ru.tsarin.service;

import ru.tsarin.entity.GameEntity;

import java.util.List;

public interface GameService {

    int save(String title, double score);

    GameEntity findById(int id);

    GameEntity findByField(String title);

    List<GameEntity> findAll();

    void update(GameEntity entity);

    void deleteById(int id);
}
