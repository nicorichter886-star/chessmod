package de.chessmod.chess;

/** Ein Zug. Felder: Index = Reihe * 8 + Linie (a1 = 0, h1 = 7, a8 = 56). promo = 0 oder Figurentyp 2..5. */
public record Move(int from, int to, int promo) {
    public static String square(int sq) {
        return "" + (char) ('a' + (sq & 7)) + (char) ('1' + (sq >> 3));
    }
}
