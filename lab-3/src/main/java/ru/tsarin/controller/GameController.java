package ru.tsarin.controller;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.tsarin.dto.GameIdResponseDto;
import ru.tsarin.dto.GameRequestDto;
import ru.tsarin.entity.GameEntity;
import ru.tsarin.service.GameService;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/games")
public class GameController {

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @PostMapping
    public ResponseEntity<GameIdResponseDto> create(@Valid @RequestBody GameRequestDto request) {
        int id = gameService.save(request.title(), request.score());
        return ResponseEntity.created(URI.create("/api/games/" + id))
                .body(new GameIdResponseDto(id));
    }

    @GetMapping
    public List<GameEntity> findAll() {
        return gameService.findAll();
    }

    @GetMapping("/{id}")
    public GameEntity findById(@PathVariable("id") int id) {
        return gameService.findById(id);
    }

    @GetMapping("/search")
    public GameEntity search(@RequestParam("title") String title) {
        return gameService.findByField(title);
    }

    @PutMapping("/{id}")
    public ResponseEntity<Void> update(@PathVariable("id") int id,
                                       @Valid @RequestBody GameRequestDto request) {
        gameService.update(new GameEntity(id, request.title(), request.score()));
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable("id") int id) {
        gameService.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
