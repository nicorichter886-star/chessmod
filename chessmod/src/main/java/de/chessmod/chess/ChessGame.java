package de.chessmod.chess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Eine laufende Partie auf dem Server (autoritativ). */
public final class ChessGame {
    public final UUID white, black;
    public final String whiteName, blackName;
    public Position position = Position.start();
    public final List<String> sanMoves = new ArrayList<>();
    public int lastFrom = -1, lastTo = -1;
    public Status status = Status.ONGOING;
    public UUID drawOfferedBy;
    /** Solo-Partie: ein Spieler steuert beide Farben. */
    public final boolean solo;
    private final Map<String, Integer> seen = new HashMap<>();

    public ChessGame(UUID white, String whiteName, UUID black, String blackName) {
        this.white = white;
        this.whiteName = whiteName;
        this.black = black;
        this.blackName = blackName;
        this.solo = white.equals(black);
        seen.put(position.repetitionKey(), 1);
    }

    public UUID opponentOf(UUID id) {
        return id.equals(white) ? black : white;
    }

    /** Fuehrt einen Zug aus, wenn er legal ist und der Spieler am Zug ist. */
    public boolean move(UUID player, int from, int to, int promo) {
        if (status != Status.ONGOING) return false;
        boolean whiteMoves = position.whiteToMove;
        if (!player.equals(whiteMoves ? white : black)) return false;
        if (promo < Position.KNIGHT || promo > Position.QUEEN) promo = Position.QUEEN;
        Move chosen = null;
        for (Move m : position.legalMoves()) {
            if (m.from() == from && m.to() == to && (m.promo() == 0 || m.promo() == promo)) {
                chosen = m;
                break;
            }
        }
        if (chosen == null) return false;
        sanMoves.add(position.san(chosen));
        position = position.after(chosen);
        lastFrom = chosen.from();
        lastTo = chosen.to();
        drawOfferedBy = null;
        int count = seen.merge(position.repetitionKey(), 1, Integer::sum);
        if (position.legalMoves().isEmpty()) {
            if (position.inCheck()) status = whiteMoves ? Status.WHITE_WINS_MATE : Status.BLACK_WINS_MATE;
            else status = Status.STALEMATE;
        } else if (position.insufficientMaterial()) {
            status = Status.INSUFFICIENT;
        } else if (count >= 3) {
            status = Status.REPETITION;
        } else if (position.halfmove >= 100) {
            status = Status.FIFTY;
        }
        return true;
    }

    public void resign(UUID player) {
        if (status != Status.ONGOING) return;
        if (solo) {
            status = position.whiteToMove ? Status.BLACK_WINS_RESIGN : Status.WHITE_WINS_RESIGN;
            return;
        }
        status = player.equals(white) ? Status.BLACK_WINS_RESIGN : Status.WHITE_WINS_RESIGN;
    }

    /** true, wenn sich der Zustand geaendert hat (Angebot gesetzt oder Remis durch gegenseitiges Angebot). */
    public boolean offerDraw(UUID player) {
        if (status != Status.ONGOING) return false;
        if (solo) {
            status = Status.DRAW_AGREED;
            return true;
        }
        if (drawOfferedBy == null) {
            drawOfferedBy = player;
            return true;
        }
        if (!drawOfferedBy.equals(player)) {
            status = Status.DRAW_AGREED;
            return true;
        }
        return false;
    }

    public boolean acceptDraw(UUID player) {
        if (status != Status.ONGOING || drawOfferedBy == null || drawOfferedBy.equals(player)) return false;
        status = Status.DRAW_AGREED;
        return true;
    }

    public boolean declineDraw(UUID player) {
        if (status != Status.ONGOING || drawOfferedBy == null || drawOfferedBy.equals(player)) return false;
        drawOfferedBy = null;
        return true;
    }
}
