package com.guessanswer.backend.web;

import com.guessanswer.backend.domain.Answer;
import com.guessanswer.backend.game.BotDifficulty;
import com.guessanswer.backend.game.ClaimResult;
import com.guessanswer.backend.game.ClaimStatus;
import com.guessanswer.backend.game.GameNotFoundException;
import com.guessanswer.backend.game.GameService;
import com.guessanswer.backend.game.GameView;
import com.guessanswer.backend.game.StartedGame;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST endpoints for playing against the computer.
 *   POST /api/games/bot            start a game
 *   GET  /api/games/{id}           current state (poll this)
 *   POST /api/games/{id}/guess     submit a guess
 */
@RestController
@RequestMapping("/api/games")
public class GameController {

    private static final String DEFAULT_PLAYER_NAME = "Player";

    public record StartBotGameRequest(@Size(max = 20) String playerName, BotDifficulty difficulty) {
    }

    public record GuessRequest(@NotBlank String playerId, @NotNull @Size(max = 100) String guess) {
    }

    /** The answer text is only included when the player actually earned or hit it. */
    public record GuessResponse(ClaimStatus status, String answerText, int pointsAwarded, String claimedBy) {
    }

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @PostMapping("/bot")
    public StartedGame startBotGame(@Valid @RequestBody StartBotGameRequest request) {
        String playerName = (request.playerName() == null || request.playerName().isBlank())
                ? DEFAULT_PLAYER_NAME
                : request.playerName().trim();
        BotDifficulty difficulty = request.difficulty() == null ? BotDifficulty.MEDIUM : request.difficulty();
        return gameService.startBotGame(playerName, difficulty);
    }

    @GetMapping("/{gameId}")
    public GameView getGame(@PathVariable String gameId) {
        return gameService.getGame(gameId);
    }

    @PostMapping("/{gameId}/guess")
    public GuessResponse submitGuess(@PathVariable String gameId, @Valid @RequestBody GuessRequest request) {
        ClaimResult result = gameService.submitGuess(gameId, request.playerId(), request.guess());
        Answer matchedAnswer = result.answer();
        return new GuessResponse(
                result.status(),
                matchedAnswer == null ? null : matchedAnswer.getAnswerText(),
                result.pointsAwarded(),
                result.claimedBy());
    }

    @ExceptionHandler(GameNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public Map<String, String> handleGameNotFound(GameNotFoundException problem) {
        return Map.of("error", problem.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> handleBadRequest(IllegalArgumentException problem) {
        return Map.of("error", problem.getMessage());
    }
}
