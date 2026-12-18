package com.guessanswer.backend.game;

public enum GameStatus {
    /** Players are ready but the first question has not started. */
    NOT_STARTED,
    /** A question is live and players can claim answers. */
    QUESTION_ACTIVE,
    /** Question finished (timer ran out or every answer was claimed). Board is fully revealed. */
    QUESTION_OVER,
    /** All questions are done. Winner can be read. */
    FINISHED
}
