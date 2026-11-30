package de.chessmod.chess;

import java.util.ArrayList;
import java.util.List;

/**
 * Komplette Schachregeln: Zuggenerierung, Rochade, en passant, Umwandlung, Schach/Matt/Patt-Erkennung, FEN.
 * Brett: board[Reihe * 8 + Linie], positiv = Weiss, negativ = Schwarz, Betrag = Figurentyp.
 */
public final class Position {
    public static final int PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
    private static final int WK = 1, WQ = 2, BK = 4, BQ = 8;
    public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private static final int[][] KNIGHT_STEPS = {{1, 2}, {2, 1}, {-1, 2}, {-2, 1}, {1, -2}, {2, -1}, {-1, -2}, {-2, -1}};
    private static final int[][] KING_STEPS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] DIAG = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[][] ORTHO = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public final int[] board = new int[64];
    public boolean whiteToMove = true;
    public int castling = 0;
    public int ep = -1;
    public int halfmove = 0;
    public int fullmove = 1;

    private Position() {}

    public static Position start() {
        return fromFen(START_FEN);
    }

    public Position copy() {
        Position p = new Position();
        System.arraycopy(board, 0, p.board, 0, 64);
        p.whiteToMove = whiteToMove;
        p.castling = castling;
        p.ep = ep;
        p.halfmove = halfmove;
        p.fullmove = fullmove;
        return p;
    }

    // ------------------------------------------------------------------ FEN

    public static Position fromFen(String fen) {
        String[] t = fen.trim().split("\\s+");
        Position p = new Position();
        String[] rows = t[0].split("/");
        for (int i = 0; i < 8; i++) {
            int r = 7 - i, f = 0;
            for (char c : rows[i].toCharArray()) {
                if (Character.isDigit(c)) {
                    f += c - '0';
                } else {
                    int type = "pnbrqk".indexOf(Character.toLowerCase(c)) + 1;
                    p.board[r * 8 + f] = Character.isUpperCase(c) ? type : -type;
                    f++;
                }
            }
        }
        p.whiteToMove = t.length < 2 || t[1].equals("w");
        if (t.length > 2) {
            for (char c : t[2].toCharArray()) {
                switch (c) {
                    case 'K' -> p.castling |= WK;
                    case 'Q' -> p.castling |= WQ;
                    case 'k' -> p.castling |= BK;
                    case 'q' -> p.castling |= BQ;
                    default -> { }
                }
            }
        }
        p.ep = (t.length > 3 && !t[3].equals("-")) ? (t[3].charAt(1) - '1') * 8 + (t[3].charAt(0) - 'a') : -1;
        p.halfmove = t.length > 4 ? Integer.parseInt(t[4]) : 0;
        p.fullmove = t.length > 5 ? Integer.parseInt(t[5]) : 1;
        return p;
    }

    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int r = 7; r >= 0; r--) {
            int empty = 0;
            for (int f = 0; f < 8; f++) {
                int p = board[r * 8 + f];
                if (p == 0) {
                    empty++;
                    continue;
                }
                if (empty > 0) {
                    sb.append(empty);
                    empty = 0;
                }
                char c = "pnbrqk".charAt(Math.abs(p) - 1);
                sb.append(p > 0 ? Character.toUpperCase(c) : c);
            }
            if (empty > 0) sb.append(empty);
            if (r > 0) sb.append('/');
        }
        sb.append(whiteToMove ? " w " : " b ");
        if (castling == 0) {
            sb.append('-');
        } else {
            if ((castling & WK) != 0) sb.append('K');
            if ((castling & WQ) != 0) sb.append('Q');
            if ((castling & BK) != 0) sb.append('k');
            if ((castling & BQ) != 0) sb.append('q');
        }
        sb.append(' ').append(ep < 0 ? "-" : Move.square(ep));
        sb.append(' ').append(halfmove).append(' ').append(fullmove);
        return sb.toString();
    }

    /** Schluessel fuer die Stellungswiederholung (en passant nur, wenn tatsaechlich schlagbar). */
    public String repetitionKey() {
        String[] t = toFen().split(" ");
        boolean epOk = false;
        if (ep >= 0) {
            for (Move m : legalMoves()) {
                if (Math.abs(board[m.from()]) == PAWN && m.to() == ep && (m.from() & 7) != (m.to() & 7)) {
                    epOk = true;
                    break;
                }
            }
        }
        return t[0] + " " + t[1] + " " + t[2] + " " + (epOk ? t[3] : "-");
    }

    // ------------------------------------------------------------------ Angriffe / Schach

    public boolean isAttacked(int sq, boolean byWhite) {
        int r = sq >> 3, f = sq & 7;
        int pr = byWhite ? r - 1 : r + 1;
        if (pr >= 0 && pr < 8) {
            for (int df = -1; df <= 1; df += 2) {
                int nf = f + df;
                if (nf >= 0 && nf < 8 && board[pr * 8 + nf] == (byWhite ? PAWN : -PAWN)) return true;
            }
        }
        if (stepHit(r, f, KNIGHT_STEPS, byWhite ? KNIGHT : -KNIGHT)) return true;
        if (stepHit(r, f, KING_STEPS, byWhite ? KING : -KING)) return true;
        if (rayHit(r, f, DIAG, byWhite ? BISHOP : -BISHOP, byWhite ? QUEEN : -QUEEN)) return true;
        return rayHit(r, f, ORTHO, byWhite ? ROOK : -ROOK, byWhite ? QUEEN : -QUEEN);
    }

    private boolean stepHit(int r, int f, int[][] steps, int piece) {
        for (int[] s : steps) {
            int nr = r + s[0], nf = f + s[1];
            if (nr >= 0 && nr < 8 && nf >= 0 && nf < 8 && board[nr * 8 + nf] == piece) return true;
        }
        return false;
    }

    private boolean rayHit(int r, int f, int[][] dirs, int p1, int p2) {
        for (int[] d : dirs) {
            int nr = r + d[0], nf = f + d[1];
            while (nr >= 0 && nr < 8 && nf >= 0 && nf < 8) {
                int q = board[nr * 8 + nf];
                if (q != 0) {
                    if (q == p1 || q == p2) return true;
                    break;
                }
                nr += d[0];
                nf += d[1];
            }
        }
        return false;
    }

    public int kingSquare(boolean white) {
        int k = white ? KING : -KING;
        for (int i = 0; i < 64; i++) if (board[i] == k) return i;
        return -1;
    }

    public boolean isKingAttacked(boolean whiteKing) {
        int k = kingSquare(whiteKing);
        return k >= 0 && isAttacked(k, !whiteKing);
    }

    public boolean inCheck() {
        return isKingAttacked(whiteToMove);
    }

    // ------------------------------------------------------------------ Zuggenerierung

    public List<Move> legalMoves() {
        List<Move> pseudo = new ArrayList<>(48);
        for (int s = 0; s < 64; s++) {
            int p = board[s];
            if (p != 0 && (p > 0) == whiteToMove) gen(s, pseudo);
        }
        List<Move> legal = new ArrayList<>(pseudo.size());
        boolean mover = whiteToMove;
        for (Move m : pseudo) {
            Position n = after(m);
            if (!n.isKingAttacked(mover)) legal.add(m);
        }
        return legal;
    }

    public List<Move> legalMovesFrom(int sq) {
        List<Move> out = new ArrayList<>();
        for (Move m : legalMoves()) if (m.from() == sq) out.add(m);
        return out;
    }

    private void gen(int from, List<Move> out) {
        int p = board[from], type = Math.abs(p);
        boolean white = p > 0;
        int r = from >> 3, f = from & 7;
        switch (type) {
            case PAWN -> {
                int dir = white ? 1 : -1;
                int nr = r + dir;
                if (nr < 0 || nr > 7) return;
                boolean promo = nr == (white ? 7 : 0);
                int t = nr * 8 + f;
                if (board[t] == 0) {
                    addPawn(from, t, promo, out);
                    int startRank = white ? 1 : 6;
                    int t2 = (r + 2 * dir) * 8 + f;
                    if (r == startRank && board[t2] == 0) out.add(new Move(from, t2, 0));
                }
                for (int df = -1; df <= 1; df += 2) {
                    int nf = f + df;
                    if (nf < 0 || nf > 7) continue;
                    int c = nr * 8 + nf;
                    if (board[c] != 0 && (board[c] > 0) != white) addPawn(from, c, promo, out);
                    else if (board[c] == 0 && c == ep) out.add(new Move(from, c, 0));
                }
            }
            case KNIGHT -> steps(from, white, KNIGHT_STEPS, out);
            case KING -> {
                steps(from, white, KING_STEPS, out);
                if (from == (white ? 4 : 60)) genCastling(white, out);
            }
            case BISHOP -> slide(from, white, DIAG, out);
            case ROOK -> slide(from, white, ORTHO, out);
            case QUEEN -> {
                slide(from, white, DIAG, out);
                slide(from, white, ORTHO, out);
            }
            default -> { }
        }
    }

    private void addPawn(int from, int to, boolean promo, List<Move> out) {
        if (promo) {
            for (int t = QUEEN; t >= KNIGHT; t--) out.add(new Move(from, to, t));
        } else {
            out.add(new Move(from, to, 0));
        }
    }

    private void steps(int from, boolean white, int[][] d, List<Move> out) {
        int r = from >> 3, f = from & 7;
        for (int[] s : d) {
            int nr = r + s[0], nf = f + s[1];
            if (nr < 0 || nr > 7 || nf < 0 || nf > 7) continue;
            int t = nr * 8 + nf, q = board[t];
            if (q == 0 || (q > 0) != white) out.add(new Move(from, t, 0));
        }
    }

    private void slide(int from, boolean white, int[][] dirs, List<Move> out) {
        int r = from >> 3, f = from & 7;
        for (int[] d : dirs) {
            int nr = r + d[0], nf = f + d[1];
            while (nr >= 0 && nr < 8 && nf >= 0 && nf < 8) {
                int t = nr * 8 + nf, q = board[t];
                if (q == 0) {
                    out.add(new Move(from, t, 0));
                } else {
                    if ((q > 0) != white) out.add(new Move(from, t, 0));
                    break;
                }
                nr += d[0];
                nf += d[1];
            }
        }
    }

    private void genCastling(boolean white, List<Move> out) {
        boolean by = !white;
        if (white) {
            if (board[4] != KING) return;
            if ((castling & WK) != 0 && board[5] == 0 && board[6] == 0 && board[7] == ROOK
                    && !isAttacked(4, by) && !isAttacked(5, by) && !isAttacked(6, by)) out.add(new Move(4, 6, 0));
            if ((castling & WQ) != 0 && board[3] == 0 && board[2] == 0 && board[1] == 0 && board[0] == ROOK
                    && !isAttacked(4, by) && !isAttacked(3, by) && !isAttacked(2, by)) out.add(new Move(4, 2, 0));
        } else {
            if (board[60] != -KING) return;
            if ((castling & BK) != 0 && board[61] == 0 && board[62] == 0 && board[63] == -ROOK
                    && !isAttacked(60, by) && !isAttacked(61, by) && !isAttacked(62, by)) out.add(new Move(60, 62, 0));
            if ((castling & BQ) != 0 && board[59] == 0 && board[58] == 0 && board[57] == 0 && board[56] == -ROOK
                    && !isAttacked(60, by) && !isAttacked(59, by) && !isAttacked(58, by)) out.add(new Move(60, 58, 0));
        }
    }

    // ------------------------------------------------------------------ Zug ausfuehren

    public Position after(Move m) {
        Position n = copy();
        n.apply(m);
        return n;
    }

    private void apply(Move m) {
        int p = board[m.from()], type = Math.abs(p);
        boolean white = p > 0;
        int captured = board[m.to()];
        board[m.to()] = p;
        board[m.from()] = 0;
        if (type == PAWN && m.to() == ep && captured == 0 && (m.from() & 7) != (m.to() & 7)) {
            board[m.to() + (white ? -8 : 8)] = 0; // en passant
            captured = PAWN;
        }
        if (m.promo() != 0) board[m.to()] = white ? m.promo() : -m.promo();
        if (type == KING && Math.abs(m.to() - m.from()) == 2) {
            if (m.to() > m.from()) {
                board[m.from() + 1] = board[m.from() + 3];
                board[m.from() + 3] = 0;
            } else {
                board[m.from() - 1] = board[m.from() - 4];
                board[m.from() - 4] = 0;
            }
        }
        if (type == KING) castling &= white ? ~(WK | WQ) : ~(BK | BQ);
        if (m.from() == 0 || m.to() == 0) castling &= ~WQ;
        if (m.from() == 7 || m.to() == 7) castling &= ~WK;
        if (m.from() == 56 || m.to() == 56) castling &= ~BQ;
        if (m.from() == 63 || m.to() == 63) castling &= ~BK;
        ep = (type == PAWN && Math.abs(m.to() - m.from()) == 16) ? (m.from() + m.to()) / 2 : -1;
        halfmove = (type == PAWN || captured != 0) ? 0 : halfmove + 1;
        if (!white) fullmove++;
        whiteToMove = !white;
    }

    // ------------------------------------------------------------------ Notation

    /** Zug in algebraischer Notation (SAN). Muss VOR dem Ausfuehren aufgerufen werden. */
    public String san(Move m) {
        int p = board[m.from()], type = Math.abs(p);
        StringBuilder sb = new StringBuilder();
        boolean capture = board[m.to()] != 0 || (type == PAWN && (m.from() & 7) != (m.to() & 7));
        if (type == KING && Math.abs(m.to() - m.from()) == 2) {
            sb.append(m.to() > m.from() ? "O-O" : "O-O-O");
        } else {
            if (type == PAWN) {
                if (capture) sb.append((char) ('a' + (m.from() & 7)));
            } else {
                sb.append("PNBRQK".charAt(type - 1));
                boolean amb = false, sameFile = false, sameRank = false;
                for (Move o : legalMoves()) {
                    if (o.to() == m.to() && o.from() != m.from() && board[o.from()] == p) {
                        amb = true;
                        if ((o.from() & 7) == (m.from() & 7)) sameFile = true;
                        if ((o.from() >> 3) == (m.from() >> 3)) sameRank = true;
                    }
                }
                if (amb) {
                    if (!sameFile) sb.append((char) ('a' + (m.from() & 7)));
                    else if (!sameRank) sb.append((char) ('1' + (m.from() >> 3)));
                    else sb.append(Move.square(m.from()));
                }
            }
            if (capture) sb.append('x');
            sb.append(Move.square(m.to()));
            if (m.promo() != 0) sb.append('=').append("PNBRQK".charAt(m.promo() - 1));
        }
        Position n = after(m);
        if (n.inCheck()) sb.append(n.legalMoves().isEmpty() ? '#' : '+');
        return sb.toString();
    }

    // ------------------------------------------------------------------ Remis-Bedingungen

    public boolean insufficientMaterial() {
        int knights = 0, bishops = 0, bishopsLight = 0, bishopsDark = 0;
        for (int s = 0; s < 64; s++) {
            int t = Math.abs(board[s]);
            if (t == PAWN || t == ROOK || t == QUEEN) return false;
            if (t == KNIGHT) knights++;
            if (t == BISHOP) {
                bishops++;
                if ((((s >> 3) + (s & 7)) & 1) == 0) bishopsDark++;
                else bishopsLight++;
            }
        }
        if (knights + bishops <= 1) return true;
        return knights == 0 && (bishopsLight == 0 || bishopsDark == 0);
    }
}
