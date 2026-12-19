package com.guessanswer.backend.game;

import java.util.Map;

/** Game snapshot plus display names, so the UI can label scores with real names. */
public record GameView(GameSnapshot game, Map<String, String> playerNames) {
}
