package com.guessanswer.backend.game;

/** Thrown when a game id does not exist (wrong id, or the game was cleaned up). */
public class GameNotFoundException extends RuntimeException {

    public GameNotFoundException(String gameId) {
        super("Game not found: " + gameId);
    }
}
