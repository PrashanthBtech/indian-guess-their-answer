package com.guessanswer.backend.game;

import java.util.Map;

/**
 * What the browser receives right after starting a game.
 * The browser keeps gameId and humanPlayerId and uses them for every later call.
 */
public record StartedGame(String gameId,
                          String humanPlayerId,
                          String botPlayerId,
                          Map<String, String> playerNames) {
}
