package de.chessmod.chess;

public enum Status {
    ONGOING,
    WHITE_WINS_MATE,
    BLACK_WINS_MATE,
    WHITE_WINS_RESIGN,
    BLACK_WINS_RESIGN,
    STALEMATE,
    INSUFFICIENT,
    REPETITION,
    FIFTY,
    DRAW_AGREED;

    public boolean over() {
        return this != ONGOING;
    }

    public static Status of(int ordinal) {
        Status[] v = values();
        return ordinal >= 0 && ordinal < v.length ? v[ordinal] : ONGOING;
    }

    public String text(String white, String black) {
        return switch (this) {
            case ONGOING -> "";
            case WHITE_WINS_MATE -> "Schachmatt! " + white + " gewinnt.";
            case BLACK_WINS_MATE -> "Schachmatt! " + black + " gewinnt.";
            case WHITE_WINS_RESIGN -> black + " gibt auf. " + white + " gewinnt.";
            case BLACK_WINS_RESIGN -> white + " gibt auf. " + black + " gewinnt.";
            case STALEMATE -> "Patt - Remis.";
            case INSUFFICIENT -> "Zu wenig Material - Remis.";
            case REPETITION -> "Dreifache Stellungswiederholung - Remis.";
            case FIFTY -> "50-Zuege-Regel - Remis.";
            case DRAW_AGREED -> "Remis vereinbart.";
        };
    }
}
