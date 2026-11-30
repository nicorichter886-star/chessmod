package de.chessmod.client;

import de.chessmod.chess.Move;
import de.chessmod.chess.Position;
import de.chessmod.chess.Status;
import de.chessmod.net.ActionPayload;
import de.chessmod.net.GameStatePayload;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** 2D-Schachbrett mit Klick-Bedienung, Zugliste, Umwandlungsauswahl, Remis und Aufgeben. */
public class ChessScreen extends Screen {
    // Schwarze Unicode-Figuren (Bauer, Springer, Laeufer, Turm, Dame, Koenig); Farbe kommt aus dem Rendering.
    private static final String[] GLYPH = {"\u265F", "\u265E", "\u265D", "\u265C", "\u265B", "\u265A"};
    private static final int LIGHT = 0xFFEEEED2, DARK = 0xFF769656;

    private record Btn(String label, Runnable action, boolean active) {}

    // Zustand
    private Position pos;
    private Status status;
    private int myColor, lastFrom, lastTo, drawState;
    private String whiteName, blackName;
    private List<String> moves;
    private boolean flipped, confirmResign;
    private int selected = -1;
    private List<Move> targets = List.of();
    private final boolean[] targetMask = new boolean[64];
    private int pendingFrom = -1, pendingTo = -1;

    // Layout
    private int sq, bx, by, panelX, btnTop;
    private static final int PANEL_W = 130;

    public ChessScreen(GameStatePayload p) {
        super(Component.literal("Schach"));
        applyState(p);
        this.flipped = myColor == 1;
    }

    // ------------------------------------------------------------------ Zustand

    private void applyState(GameStatePayload p) {
        pos = Position.fromFen(p.fen());
        status = Status.of(p.status());
        myColor = p.myColor();
        whiteName = p.whiteName();
        blackName = p.blackName();
        lastFrom = p.lastFrom();
        lastTo = p.lastTo();
        drawState = p.drawState();
        moves = p.moves();
        confirmResign = false;
        pendingFrom = pendingTo = -1;
        setSelection(-1);
    }

    public void update(GameStatePayload p) {
        applyState(p);
        if (this.minecraft != null && this.minecraft.screen == this) rebuildWidgets();
    }

    public boolean isMyTurn() {
        return myColor == 2 || pos.whiteToMove == (myColor == 0);
    }

    public boolean isOver() {
        return status.over();
    }

    private void setSelection(int sq) {
        selected = sq;
        java.util.Arrays.fill(targetMask, false);
        if (sq < 0) {
            targets = List.of();
        } else {
            targets = pos.legalMovesFrom(sq);
            for (Move m : targets) targetMask[m.to()] = true;
        }
    }

    private void send(int action, int from, int to, int promo) {
        ClientPlayNetworking.send(new ActionPayload(action, from, to, promo));
    }

    // ------------------------------------------------------------------ Layout / Widgets

    @Override
    protected void init() {
        sq = Math.max(14, Math.min((this.height - 20) / 8, (this.width - PANEL_W - 40) / 8));
        int total = sq * 8 + 12 + PANEL_W;
        bx = Math.max(8, (this.width - total) / 2);
        by = (this.height - sq * 8) / 2;
        panelX = bx + sq * 8 + 12;
        buildButtons();
    }

    private void buildButtons() {
        List<Btn> list = new ArrayList<>();
        if (!status.over()) {
            if (myColor == 2) {
                list.add(new Btn("Remis", () -> send(ActionPayload.OFFER_DRAW, 0, 0, 0), true));
            } else if (drawState == 2) {
                list.add(new Btn("Remis annehmen", () -> send(ActionPayload.ACCEPT_DRAW, 0, 0, 0), true));
                list.add(new Btn("Remis ablehnen", () -> send(ActionPayload.DECLINE_DRAW, 0, 0, 0), true));
            } else {
                list.add(new Btn(drawState == 1 ? "Remis angeboten..." : "Remis anbieten",
                        () -> send(ActionPayload.OFFER_DRAW, 0, 0, 0), drawState == 0));
            }
            list.add(new Btn(confirmResign ? "Wirklich aufgeben?" : "Aufgeben", () -> {
                if (confirmResign) {
                    send(ActionPayload.RESIGN, 0, 0, 0);
                } else {
                    confirmResign = true;
                    rebuildWidgets();
                }
            }, true));
        }
        list.add(new Btn("Brett drehen", () -> flipped = !flipped, true));
        list.add(new Btn("Schlie\u00dfen", this::onClose, true));

        int h = 20, gap = 2;
        int y = this.height - 8 - list.size() * (h + gap) + gap;
        btnTop = y;
        for (Btn b : list) {
            Button w = Button.builder(Component.literal(b.label()), btn -> b.action().run())
                    .bounds(panelX, y, PANEL_W, h).build();
            w.active = b.active();
            addRenderableWidget(w);
            y += h + gap;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ Rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        drawBoard(g);
        drawPanel(g);
        if (pendingFrom >= 0) drawPromotion(g);
    }

    private void drawBoard(GuiGraphicsExtractor g) {
        g.fill(bx - 3, by - 3, bx + sq * 8 + 3, by + sq * 8 + 3, 0xFF2B2B2B);
        int kingSq = pos.inCheck() ? pos.kingSquare(pos.whiteToMove) : -1;
        for (int row = 0; row < 8; row++) {
            for (int col = 0; col < 8; col++) {
                int file = flipped ? 7 - col : col;
                int rank = flipped ? row : 7 - row;
                int s = rank * 8 + file;
                int x = bx + col * sq, y = by + row * sq;
                boolean dark = ((file + rank) & 1) == 0;
                g.fill(x, y, x + sq, y + sq, dark ? DARK : LIGHT);
                if (s == lastFrom || s == lastTo) g.fill(x, y, x + sq, y + sq, 0x80F5F542);
                if (s == selected) g.fill(x, y, x + sq, y + sq, 0xA0F7EC3E);
                if (s == kingSq) g.fill(x, y, x + sq, y + sq, 0x99FF2020);

                int piece = pos.board[s];
                if (piece != 0) drawPiece(g, piece, x, y, sq);

                if (targetMask[s]) {
                    if (piece != 0) {
                        g.fill(x, y, x + sq, y + sq, 0x66FF3030);
                    } else {
                        int d = Math.max(4, sq / 4);
                        int o = (sq - d) / 2;
                        g.fill(x + o, y + o, x + o + d, y + o + d, 0x7014510A);
                    }
                }
                int label = dark ? LIGHT : DARK;
                if (row == 7) g.text(this.font, String.valueOf((char) ('a' + file)), x + sq - 7, y + sq - 9, label, false);
                if (col == 0) g.text(this.font, String.valueOf((char) ('1' + rank)), x + 2, y + 2, label, false);
            }
        }
    }

    private void drawPiece(GuiGraphicsExtractor g, int piece, int x, int y, int size) {
        String glyph = GLYPH[Math.abs(piece) - 1];
        boolean white = piece > 0;
        float scale = size / 9.5f;
        float gw = this.font.width(glyph) * scale;
        float gh = this.font.lineHeight * scale;
        int outline = white ? 0xFF000000 : 0xFFEDEDED;
        int fill = white ? 0xFFFFFFFF : 0xFF161616;
        g.pose().pushMatrix();
        g.pose().translate(x + (size - gw) / 2f, y + (size - gh) / 2f);
        g.pose().scale(scale, scale);
        g.text(this.font, glyph, -1, 0, outline, false);
        g.text(this.font, glyph, 1, 0, outline, false);
        g.text(this.font, glyph, 0, -1, outline, false);
        g.text(this.font, glyph, 0, 1, outline, false);
        g.text(this.font, glyph, 0, 0, fill, false);
        g.pose().popMatrix();
    }

    private void drawPlayer(GuiGraphicsExtractor g, int x, int y, int color) {
        boolean turn = !status.over() && (pos.whiteToMove == (color == 0));
        g.fill(x, y, x + 9, y + 9, 0xFF000000);
        g.fill(x + 1, y + 1, x + 8, y + 8, color == 0 ? 0xFFFFFFFF : 0xFF161616);
        String n = (color == 0 ? whiteName : blackName) + (color == myColor ? " (du)" : "");
        g.text(this.font, n, x + 14, y + 1, turn ? 0xFFFFFF55 : 0xFFBBBBBB, false);
    }

    private void drawPanel(GuiGraphicsExtractor g) {
        int x = panelX, y = by;
        g.text(this.font, "Schach", x, y, 0xFFFFD866, true);
        y += 16;
        drawPlayer(g, x, y, flipped ? 0 : 1);
        y += 13;
        drawPlayer(g, x, y, flipped ? 1 : 0);
        y += 18;

        String s;
        int col;
        if (status.over()) {
            s = status.text(whiteName, blackName);
            col = 0xFFFFB060;
        } else if (pos.inCheck()) {
            s = myColor == 2 ? "Schach!" : (isMyTurn() ? "Du stehst im Schach!" : "Gegner steht im Schach!");
            col = 0xFFFF5555;
        } else {
            s = myColor == 2 ? (pos.whiteToMove ? "Wei\u00df ist am Zug" : "Schwarz ist am Zug")
                    : (isMyTurn() ? "Du bist am Zug" : "Gegner ist am Zug");
            col = 0xFFA0FFA0;
        }
        for (String line : wrap(s, PANEL_W)) {
            g.text(this.font, line, x, y, col, false);
            y += 10;
        }
        if (drawState == 2 && !status.over()) {
            g.text(this.font, "Remis-Angebot erhalten", x, y, 0xFFFFFF55, false);
            y += 10;
        }
        y += 6;
        g.text(this.font, "Z\u00fcge", x, y, 0xFFFFD866, false);
        y += 11;

        List<String> lines = new ArrayList<>();
        for (int i = 0; i < moves.size(); i += 2) {
            String l = (i / 2 + 1) + ". " + moves.get(i) + (i + 1 < moves.size() ? "  " + moves.get(i + 1) : "");
            lines.add(l);
        }
        int rows = Math.max(0, (btnTop - 4 - y) / 10);
        for (int i = Math.max(0, lines.size() - rows); i < lines.size(); i++) {
            g.text(this.font, lines.get(i), x, y, 0xFFDDDDDD, false);
            y += 10;
        }
    }

    private List<String> wrap(String s, int maxW) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String w : s.split(" ")) {
            String t = cur.length() == 0 ? w : cur + " " + w;
            if (this.font.width(t) > maxW && cur.length() > 0) {
                out.add(cur.toString());
                cur = new StringBuilder(w);
            } else {
                cur = new StringBuilder(t);
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    private static final int[] PROMO_TYPES = {Position.QUEEN, Position.ROOK, Position.BISHOP, Position.KNIGHT};

    private int promoX() {
        return bx + (sq * 8 - 4 * sq) / 2;
    }

    private int promoY() {
        return by + (sq * 8 - sq) / 2;
    }

    private void drawPromotion(GuiGraphicsExtractor g) {
        g.fill(bx, by, bx + sq * 8, by + sq * 8, 0x99000000);
        int px = promoX(), py = promoY();
        g.fill(px - 3, py - 3, px + 4 * sq + 3, py + sq + 3, 0xFF2B2B2B);
        for (int i = 0; i < 4; i++) {
            g.fill(px + i * sq, py, px + (i + 1) * sq, py + sq, (i & 1) == 0 ? LIGHT : DARK);
            int type = PROMO_TYPES[i];
            drawPiece(g, pos.whiteToMove ? type : -type, px + i * sq, py, sq);
        }
    }

    // ------------------------------------------------------------------ Eingabe

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        double mx = event.x(), my = event.y();

        if (pendingFrom >= 0) {
            int i = (int) Math.floor((mx - promoX()) / (double) sq);
            boolean inside = my >= promoY() && my < promoY() + sq && i >= 0 && i < 4;
            if (inside && event.button() == 0) send(ActionPayload.MOVE, pendingFrom, pendingTo, PROMO_TYPES[i]);
            pendingFrom = pendingTo = -1;
            return true;
        }
        if (event.button() != 0) {
            setSelection(-1);
            return false;
        }
        int col = (int) Math.floor((mx - bx) / (double) sq);
        int row = (int) Math.floor((my - by) / (double) sq);
        if (col < 0 || col > 7 || row < 0 || row > 7 || mx < bx || my < by) {
            return false;
        }
        if (status.over() || !isMyTurn()) return true;

        int file = flipped ? 7 - col : col;
        int rank = flipped ? row : 7 - row;
        int s = rank * 8 + file;

        if (selected >= 0) {
            Move chosen = null;
            boolean promo = false;
            for (Move m : targets) {
                if (m.to() == s) {
                    chosen = m;
                    if (m.promo() != 0) promo = true;
                }
            }
            if (chosen != null) {
                if (promo) {
                    pendingFrom = selected;
                    pendingTo = s;
                } else {
                    send(ActionPayload.MOVE, selected, s, 0);
                }
                setSelection(-1);
                return true;
            }
        }
        int piece = pos.board[s];
        if (piece != 0 && (piece > 0) == pos.whiteToMove && s != selected) setSelection(s);
        else setSelection(-1);
        return true;
    }
}
