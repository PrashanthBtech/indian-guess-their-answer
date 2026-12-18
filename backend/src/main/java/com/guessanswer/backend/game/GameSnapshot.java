package com.guessanswer.backend.game;

import java.util.List;
import java.util.Map;

/**
 * Everything the UI needs to draw the game at one moment.
 * The server sends this to both players after every change.
 */
public record GameSnapshot(String sessionId,
                           GameStatus status,
                           int roundNumber,
                           int totalRounds,
                           int questionNumberInRound,
                           int questionsPerRound,
                           int multiplier,
                           String category,
                           String questionText,
                           long secondsRemaining,
                           List<BoardEntry> board,
                           Map<String, Integer> scores,
                           List<String> winnerIds) {
}
