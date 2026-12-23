package kljova;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class ChessScreen extends Screen {
    private static final Random R = new Random();
    private static final Set<String> used = new HashSet<>();
    private final LivingEntity mob;
    private final boolean dragon, friendly, full;
    private final Foe foe;
    private Chess game;
    private boolean started, playerWhite = true, mated, endWon, dragging;
    private int movesLeft = 1, timeLeft, wait, ending, introTicks, preDelay, idle;
    private int selected = -1, lastFrom = -1, lastTo = -1, animFrom = -1, animTo = -1, preFrom = -1, preTo = -1, arrowFrom = -1;
    private long introStart, animStart, brilliantAt, talkAt, landAt, promoAt;
    private int promoFrom = -1, promoTo = -1;
    private static final String PROMOS = "qrbn";
    private String msg = "", talk = "";
    private final Set<List<Integer>> arrows = new LinkedHashSet<>();

    public ChessScreen(LivingEntity mob, boolean friendly) {
        super(Component.literal("Chess Duel"));
        this.mob = mob; this.friendly = friendly;
        dragon = mob instanceof EnderDragon;
        foe = Foe.of(mob);
        full = foe.elo() > 0;
        game = full ? Chess.start() : puzzle(foe.tier());
        if (!full) { playerWhite = game.white; movesLeft = foe.tier() >= 3 ? 2 : 1; }
    }
    private static Chess puzzle(int tier) {
        List<String> list = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                ChessScreen.class.getResourceAsStream("/assets/kljovachess/puzzles.txt"), StandardCharsets.UTF_8))) {
            in.lines().filter(l -> l.startsWith(tier + "|")).forEach(l -> list.add(l.substring(2)));
        } catch (IOException e) { throw new UncheckedIOException(e); }
        List<String> fresh = list.stream().filter(f -> !used.contains(f)).toList();
        if (fresh.isEmpty()) { used.removeAll(list); fresh = list; }
        String f = fresh.get(R.nextInt(fresh.size()));
        used.add(f);
        return Chess.fen(f);
    }

    // ---------- flow ----------
    @Override protected void init() {
        if (started || introStart != 0) return;
        introStart = System.currentTimeMillis();
        minecraft.options.hideGui = true;
        Cinematic.start(mob, dragon);
        Effects.sound(mob);
    }
    @Override public void removed() { Cinematic.stop(); minecraft.options.hideGui = false; }
    @Override public boolean isPauseScreen() { return started; }
    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float d) {
        if (started) g.fillGradient(0, 0, width, height, 0xF0140B22, 0xF0302050);
    }
    private long introTime() { return System.currentTimeMillis() - introStart; }
    private int vsTime() { return dragon ? 3600 : 1000; }
    private boolean buttonsReady() { return introTime() > vsTime() + 500; }

    private void accept() {
        started = true; Cinematic.stop(); minecraft.options.hideGui = false;
        timeLeft = dragon ? 12000 : full ? 6000 : movesLeft == 2 ? 600 : 300;
        msg = full ? "Checkmate your opponent!" : (playerWhite ? "White" : "Black") + " to move: mate in " + movesLeft;
        say("start");
        own("vs");
    }
    private void finish(boolean won) {
        ClientPlayNetworking.send(new KljovaMod.Result(mob.getId(), won));
        own(won ? "win" : "lose");
        minecraft.setScreen(won && dragon ? new CreditsScreen() : null);
    }
    private void end(boolean won, String text, int ticks) {
        endWon = won; msg = text; ending = ticks; wait = 0; promoFrom = -1; preFrom = preTo = selected = -1; dragging = false;
        if (full) say(won ? "defeat" : "win");
    }
    private void say(String event) { talk = Foe.talk(mob, event); talkAt = System.currentTimeMillis(); idle = 0; }
    private void own(String name) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(
            ResourceLocation.fromNamespaceAndPath("kljovachess", name)), 1f));
    }
    private void play(Chess.Move m, boolean animate) {
        boolean capture = game.b[m.to()] != '.';
        char t = Character.toLowerCase(game.b[m.from()]);
        game.make(m);
        lastFrom = m.from(); lastTo = m.to();
        animFrom = m.from(); animTo = m.to(); animStart = animate ? System.currentTimeMillis() : 0;
        landAt = System.currentTimeMillis() + (animate ? 280 : 0);
        if (capture) own("capture"); else own(animate && (t == 'r' || t == 'b' || t == 'q') ? "slide" : "move");
    }
    private void playerMove(Chess.Move m, boolean animate) {
        Chess before = game.copy();
        selected = preFrom = preTo = -1; preDelay = 0; arrows.clear();
        play(m, animate);
        boolean brilliant;
        if (game.mate()) {
            brilliant = !full && Chess.sacrifice(before, m);
            end(true, "CHECKMATE!", brilliant ? 50 : 25);
        } else if (!full) {
            if (movesLeft == 2 && game.forcedMate()) {
                brilliant = Chess.sacrifice(before, m);
                movesLeft = 1; wait = brilliant ? 45 : 20; msg = "Correct! Now finish it.";
            } else { end(false, "Not mate!", 40); return; }
        } else {
            brilliant = Chess.brilliant(before, m);
            if (game.draw()) { restart(); return; }
            wait = brilliant ? 45 : 16 + R.nextInt(20);
            msg = "Opponent is thinking... (premove)";
            if (brilliant) say("brilliant"); else if (before.b[m.to()] != '.') say("lost");
        }
        if (brilliant) { brilliantAt = System.currentTimeMillis(); own("brilliant"); }
    }
    private void restart() { game = Chess.start(); lastFrom = lastTo = animTo = preFrom = preTo = -1; msg = "Draw! New game."; }

    @Override public void tick() {
        if (!started) { Effects.particles(mob, dragon, ++introTicks); if (introTime() >= vsTime() && introTime() < vsTime() + 50) own("vs"); return; }
        if (ending > 0) { if (--ending == 0) finish(endWon); return; }
        if (--timeLeft <= 0) { end(false, "Time's up!", 30); return; }
        if (timeLeft <= 100 && timeLeft % 20 == 0) own("tick");
        if (full && ++idle > 300) say("idle");
        if (wait > 0 && --wait == 0) {
            List<Chess.Move> legal = game.moves();
            if (legal.isEmpty()) { restart(); return; }
            Chess.Move m = game.bot(full ? foe.elo() : 400);
            boolean capture = game.b[m.to()] != '.';
            play(m, true);
            if (game.mate()) { mated = true; end(false, "CHECKMATE! Look at the board...", 60); }
            else if (full && game.draw()) restart();
            else {
                preDelay = 7; msg = full ? "Your move" : "Mate in 1!";
                if (full && game.inCheck(game.white)) say("check"); else if (full && capture) say("capture");
            }
        }
        if (preDelay > 0 && --preDelay == 0 && preFrom >= 0) {
            int f = preFrom, t = preTo; preFrom = preTo = -1;
            Chess.Move m = find(f, t);
            if (m != null) tryMove(f, t, true);
        }
    }
    private Chess.Move find(int from, int to) {
        for (Chess.Move m : game.moves()) if (m.from() == from && m.to() == to && (m.promo() == ' ' || m.promo() == 'q')) return m;
        return null;
    }

    // ---------- input ----------
    private int sq() { return Math.max(14, Math.min((height - 48) / 8, (width - 190) / 8)); }
    private int left() { return width / 2 - sq() * 4; }
    private int top() { return 36; }
    /** Screen cell to board index; the board is flipped when the player is black. */
    private int square(double mx, double my) {
        int c = (int) Math.floor((mx - left()) / sq()), r = (int) Math.floor((my - top()) / sq());
        if (c < 0 || c > 7 || r < 0 || r > 7) return -1;
        return playerWhite ? r * 8 + c : 63 - (r * 8 + c);
    }
    private int sx(int i) { return left() + (playerWhite ? i % 8 : 7 - i % 8) * sq(); }
    private int sy(int i) { return top() + (playerWhite ? i / 8 : 7 - i / 8) * sq(); }

    @Override public boolean mouseClicked(double mx, double my, int button) {
        if (!started) {
            if (button == 0 && buttonsReady() && my >= height - 30 && my < height - 8) {
                if (mx >= width / 2 - 125 && mx < width / 2 - 5) accept();
                else if (mx >= width / 2 + 5 && mx < width / 2 + 125) finish(false);
            }
            return true;
        }
        if (ending > 0) return true;
        if (promoFrom >= 0) { // promotion menu is open
            int i = promoIndex(mx, my);
            if (button == 0 && i >= 0) {
                for (Chess.Move m : game.moves())
                    if (m.from() == promoFrom && m.to() == promoTo && m.promo() == PROMOS.charAt(i)) {
                        promoFrom = -1; own("vs"); playerMove(m, true); break;
                    }
            } else promoFrom = -1; // click elsewhere cancels
            return true;
        }
        int s = square(mx, my);
        if (button == 1) { arrowFrom = s; return true; }
        arrows.clear();
        if (s < 0) return true;
        if (Chess.own(game.b[s], playerWhite)) { selected = s; dragging = true; return true; }
        if (selected >= 0) tryMove(selected, s, true);
        return true;
    }
    private void tryMove(int from, int to, boolean animate) {
        if (wait > 0) { // premove
            if (full) { preFrom = from; preTo = to; own("tick"); }
            selected = -1;
            return;
        }
        Chess.Move m = find(from, to);
        if (m == null) selected = -1;
        else if (m.promo() == ' ') playerMove(m, animate);
        else { promoFrom = from; promoTo = to; promoAt = System.currentTimeMillis(); selected = -1; own("tick"); }
    }
    @Override public boolean mouseReleased(double mx, double my, int button) {
        if (!started) return true;
        int to = square(mx, my);
        if (button == 0 && dragging) {
            dragging = false;
            if (to >= 0 && selected >= 0 && to != selected) tryMove(selected, to, false);
        } else if (button == 1 && arrowFrom >= 0) {
            if (to == arrowFrom) { preFrom = preTo = selected = -1; arrows.clear(); }
            else if (to >= 0) { List<Integer> a = List.of(arrowFrom, to); if (!arrows.remove(a)) arrows.add(a); }
            arrowFrom = -1;
        }
        return true;
    }

    // ---------- drawing ----------
    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        if (!started) { intro(g, mx, my); return; }
        String name = full ? mob.getType().getDescription().getString() + "  " + foe.elo() + " ELO" : "Puzzle Duel  " + "\u2605".repeat(foe.stars());
        int sec = (timeLeft + 19) / 20;
        g.drawCenteredString(font, name, width / 2, 6, 0xFFFFD700);
        g.drawCenteredString(font, "\u2764  " + msg + "   " + String.format("%d:%02d", sec / 60, sec % 60), width / 2, 20,
            timeLeft <= 100 ? 0xFFFF4444 : 0xFFFFFFFF);
        board(g, mx, my);
        if (promoFrom >= 0) promotion(g, mx, my);
        int w = Math.max(50, left() - 12), bottom = top() + sq() * 8;
        side(g, 6, w, bottom, minecraft.player, "YOU", playerWhite, mx, my);
        side(g, width - 6 - w, w, bottom, mob, mob.getType().getDescription().getString(), !playerWhite, mx, my);
        if (!talk.isEmpty() && System.currentTimeMillis() - talkAt < 4000) bubble(g, width - 6 - w, w);
        if (brilliantAt != 0 && System.currentTimeMillis() - brilliantAt < 2000) brilliant(g, System.currentTimeMillis() - brilliantAt);
    }
    private void board(GuiGraphics g, int mx, int my) {
        int s = sq(), x0 = left(), y0 = top();
        g.fill(x0 - 3, y0 - 3, x0 + s * 8 + 3, y0 + s * 8 + 3, 0xFF302E2B);
        for (int i = 0; i < 64; i++) {
            int x = sx(i), y = sy(i);
            g.fill(x, y, x + s, y + s, (i / 8 + i % 8) % 2 == 0 ? 0xFFEBECD0 : 0xFF739552);
            if (i == lastFrom || i == lastTo || i == selected) g.fill(x, y, x + s, y + s, 0x80F5F649);
            if (i == preFrom || i == preTo) g.fill(x, y, x + s, y + s, 0xB0E04040);
            if (mated && game.b[i] == (playerWhite ? 'K' : 'k')) g.fill(x, y, x + s, y + s, 0xD0FF2020);
            if (mated && i == lastTo) g.fill(x, y, x + s, y + s, 0xC0FF8800);
        }
        float t = Math.min(1f, (System.currentTimeMillis() - animStart) / 280f);
        for (int i = 0; i < 64; i++) {
            if (game.b[i] == '.' || i == animTo && t < 1 || dragging && i == selected) continue;
            piece(g, game.b[i], sx(i), sy(i), s);
        }
        if (animTo >= 0 && t < 1) {
            float e = t * t * (3 - 2 * t);
            piece(g, game.b[animTo], Math.round(sx(animFrom) + (sx(animTo) - sx(animFrom)) * e),
                Math.round(sy(animFrom) + (sy(animTo) - sy(animFrom)) * e), s);
        }
        if (selected >= 0 && wait == 0) for (Chess.Move m : game.moves()) if (m.from() == selected)
            g.fill(sx(m.to()) + s / 2 - 3, sy(m.to()) + s / 2 - 3, sx(m.to()) + s / 2 + 3, sy(m.to()) + s / 2 + 3, 0x66000000);
        for (List<Integer> a : arrows) arrow(g, a.get(0), a.get(1));
        stomp(g, s);
        if (dragging && selected >= 0) { // the held piece follows the mouse
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            piece(g, game.b[selected], mx - s / 2, my - s / 2, s);
            g.pose().popPose();
        }
    }
    /** Shockwave, flying dirt and stone when a piece slams down. */
    private void stomp(GuiGraphics g, int s) {
        long ms = System.currentTimeMillis() - landAt;
        if (animTo < 0 || ms < 0 || ms > 450) return;
        float t = ms / 450f;
        int cx = sx(animTo) + s / 2, cy = sy(animTo) + s * 3 / 4, alpha = (int) (255 * (1 - t));
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        int rx = (int) (s * (0.4f + t)), ry = rx / 3;
        for (int a = 0; a < 40; a++) { // shockwave ring
            int x = cx + (int) (Math.cos(a * Math.PI / 20) * rx), y = cy + (int) (Math.sin(a * Math.PI / 20) * ry);
            g.fill(x - 1, y - 1, x + 1, y + 1, alpha << 24 | 0xFFFFFF);
        }
        Random r = new Random(landAt);
        int[] colors = {0x8B5A2B, 0x6B6B6B, 0xC2A878};
        for (int i = 0; i < 22; i++) {
            float vx = (r.nextFloat() - 0.5f) * s * 2.6f, vy = -r.nextFloat() * s * 1.4f;
            int x = cx + (int) (vx * t), y = cy + (int) (vy * t + s * 1.8f * t * t), size = 1 + r.nextInt(3);
            g.fill(x, y, x + size, y + size, alpha << 24 | colors[i % 3]);
        }
        g.pose().popPose();
    }
    private int promoIndex(double mx, double my) {
        int size = sq() * 2, x0 = width / 2 - size * 2, y0 = height / 2 - size / 2;
        return mx < x0 || mx >= x0 + size * 4 || my < y0 || my >= y0 + size ? -1 : (int) (mx - x0) / size;
    }
    /** Four cards drop in one after another; the hovered one grows and glows. */
    private void promotion(GuiGraphics g, int mx, int my) {
        int size = sq() * 2, x0 = width / 2 - size * 2, y0 = height / 2 - size / 2, hover = promoIndex(mx, my);
        long ms = System.currentTimeMillis() - promoAt;
        g.pose().pushPose();
        g.pose().translate(0, 0, 380);
        g.fill(0, 0, width, height, 0xA0000000);
        g.drawCenteredString(font, "CHOOSE YOUR PROMOTION!", width / 2, y0 - 18, ms / 200 % 2 == 0 ? 0xFFFFE030 : 0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            float t = Math.max(0, Math.min(1, (ms - i * 90) / 260f));
            if (t == 0) continue;
            int x = x0 + i * size, y = y0 - (int) ((1 - t * t) * height / 2), grow = i == hover ? 4 : 0;
            g.fill(x + 2 - grow, y - grow, x + size - 2 + grow, y + size + grow, i == hover ? 0xFFFFE030 : 0xFF739552);
            g.fill(x + 4 - grow, y + 2 - grow, x + size - 4 + grow, y + size - 2 + grow, 0xFFEBECD0);
            char p = PROMOS.charAt(i);
            int bob = i == hover ? (int) (Math.sin(ms / 100.0) * 3) : 0;
            piece(g, playerWhite ? Character.toUpperCase(p) : p, x + 4, y + 4 + bob, size - 8);
        }
        g.pose().popPose();
    }
    private void piece(GuiGraphics g, char p, int x, int y, int s) {
        String n = (Character.isUpperCase(p) ? "w" : "b") + Character.toLowerCase(p);
        RenderSystem.enableBlend();
        g.blit(ResourceLocation.fromNamespaceAndPath("kljovachess", "textures/piece/" + n + ".png"), x, y, s, s, 0f, 0f, 64, 64, 64, 64);
    }
    private void arrow(GuiGraphics g, int from, int to) {
        int s = sq(), half = Math.max(2, s / 10), head = Math.max(6, s / 2);
        float x1 = sx(from) + s / 2f, y1 = sy(from) + s / 2f, dx = sx(to) + s / 2f - x1, dy = sy(to) + s / 2f - y1;
        int len = Math.round((float) Math.sqrt(dx * dx + dy * dy));
        g.pose().pushPose();
        g.pose().translate(x1, y1, 200);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        g.fill(s / 4, -half, len - head, half, 0xCCFFAA00);
        for (int i = 0; i < head; i++) {
            int w = Math.max(1, (head - i) * 2 / 3);
            g.fill(len - head + i, -w, len - head + i + 1, w, 0xCCFFAA00);
        }
        g.pose().popPose();
    }
    /** Portrait, captured pieces and material lead for one side. */
    private void side(GuiGraphics g, int x, int w, int bottom, LivingEntity who, String name, boolean white, int mx, int my) {
        int y = top(), ph = Math.min(90, bottom - y - 62);
        g.fill(x, y, x + w, bottom, 0xAA000000);
        g.fill(x, y, x + w, y + 2, who == mob ? 0xFFE04040 : 0xFF40A0FF);
        g.drawCenteredString(font, font.plainSubstrByWidth(name, w - 4), x + w / 2, y + 6, 0xFFFFFFFF);
        portrait(g, who, x + 2, y + 18, x + w - 2, y + 18 + ph, mx, my);
        if (!full) return;
        String start = white ? "QRRBBNNPPPPPPPP" : "qrrbbnnpppppppp"; // the pieces this side captured are the other colour
        String theirs = white ? start.toLowerCase() : start.toUpperCase();
        List<Character> left = new ArrayList<>();
        for (char c : game.b) left.add(c);
        int cx = x + 2, cy = y + 22 + ph;
        for (char c : theirs.toCharArray()) {
            if (left.remove(Character.valueOf(c))) continue;
            if (cx + 11 > x + w) { cx = x + 2; cy += 11; }
            if (cy + 11 < bottom - 10) piece(g, c, cx, cy, 11);
            cx += 8;
        }
        int lead = game.material() * (white ? 1 : -1);
        if (lead > 0) g.drawString(font, "+" + lead, x + 4, bottom - 11, 0xFF7CFF6B);
    }
    private void portrait(GuiGraphics g, LivingEntity who, int x1, int y1, int x2, int y2, int mx, int my) {
        float bob = (float) Math.sin(System.currentTimeMillis() / 300.0) * 2;
        if (who instanceof EnderDragon) {
            float k = Math.min(x2 - x1, y2 - y1) / 24f;
            g.pose().pushPose();
            g.pose().translate((x1 + x2) / 2f, (y1 + y2) / 2f + bob * 2, 0);
            g.pose().scale(k, k, 1);
            g.renderItem(new ItemStack(Items.DRAGON_HEAD), -8, -8);
            g.pose().popPose();
            return;
        }
        float tall = Math.max(who.getBbHeight(), who.getBbWidth() * 1.3f);
        int scale = Math.max(1, (int) ((y2 - y1) * 0.8f / Math.max(1f, tall)));
        InventoryScreen.renderEntityInInventoryFollowsMouse(g, x1, y1 + (int) bob, x2, y2 + (int) bob, scale, 0.0625f, mx, my, who);
    }
    private void bubble(GuiGraphics g, int x, int w) {
        int chars = (int) Math.min(talk.length(), (System.currentTimeMillis() - talkAt) / 30);
        var text = Component.literal(talk.substring(0, chars));
        int h = font.split(Component.literal(talk), w - 8).size() * 9 + 8, y = top() + 17;
        g.pose().pushPose();
        g.pose().translate(0, 0, 350);
        g.fill(x, y, x + w, y + h, 0xF0FFFFFF);
        g.fill(x + w / 2 - 3, y + h, x + w / 2 + 3, y + h + 4, 0xF0FFFFFF);
        g.drawWordWrap(font, text, x + 4, y + 4, w - 8, 0xFF201030);
        g.pose().popPose();
    }
    private void circle(GuiGraphics g, int r, int color) {
        for (int y = -r; y <= r; y++) { int x = (int) Math.sqrt(r * r - y * y); g.fill(-x, y, x, y + 1, color); }
    }
    /** Light blue circle with two white exclamation marks, rays and a banner. */
    private void brilliant(GuiGraphics g, long ms) {
        float t = Math.min(1f, ms / 350f), pop = 1 + 2.7f * (float) Math.pow(t - 1, 3) + 1.7f * (float) Math.pow(t - 1, 2);
        g.pose().pushPose();
        g.pose().translate(width / 2f, height / 2f, 400);
        for (int i = 0; i < 16; i++) {
            g.pose().pushPose();
            g.pose().mulPose(Axis.ZP.rotationDegrees(i * 22.5f + ms / 15f));
            int far = 40 + (int) (Math.min(ms, 600) / 8);
            g.fill(far, -1, far + 25, 1, ms < 1500 ? 0xAA8FF5FF : 0x448FF5FF);
            g.pose().popPose();
        }
        g.pose().scale(pop, pop, 1);
        circle(g, 34, 0xFF0E6E78);
        circle(g, 31, 0xFF26C2C9);
        for (int dx : new int[]{-10, 10}) {
            g.fill(dx - 4, -20, dx + 4, 6, 0xFFFFFFFF);
            g.fill(dx - 4, 11, dx + 4, 19, 0xFFFFFFFF);
        }
        g.pose().scale(2, 2, 1);
        g.drawCenteredString(font, "BRILLIANT!", 0, 21, 0xFF5FFBFF);
        g.pose().popPose();
    }
    /** Anime style versus screen over the cinematic camera. */
    private void intro(GuiGraphics g, int mx, int my) {
        long ms = introTime(), t = ms - vsTime();
        Effects.overlay(g, width, height, dragon, ms);
        if (t < 0) return;
        float in = Math.min(1f, t / 300f), ease = 1 - (1 - in) * (1 - in);
        int shake = t > 300 && t < 650 ? (int) (Math.sin(t / 15.0) * 4) : 0;
        int y1 = height / 2 + 4, y2 = height - 36, h = y2 - y1;
        int slide = (int) ((1 - ease) * width / 2);
        for (int row = 0; row < h; row++) { // two slanted panels
            int cut = width / 2 + h / 4 - row / 2;
            g.fill(-slide, y1 + row + shake, cut - 3 - slide, y1 + row + 1 + shake, 0xE01C4E9E);
            g.fill(cut + 3 + slide, y1 + row + shake, width + slide, y1 + row + 1 + shake, 0xE09E1C2E);
        }
        for (int i = 0; i < 26; i++) { // speed lines
            int y = y1 + (i * 37) % Math.max(1, h), x = (int) ((i * 97 + ms) % (width / 2 + 60)) - 60;
            g.fill(x, y, x + 40, y + 1, 0x66FFFFFF);
            g.fill(width - x - 40, y, width - x, y + 1, 0x66FFFFFF);
        }
        int pw = Math.min(90, width / 4);
        portrait(g, minecraft.player, 8 - slide, y1 + 2, 8 + pw - slide, y2 - 12, mx, my);
        portrait(g, mob, width - 8 - pw + slide, y1 + 2, width - 8 + slide, y2 - 12, mx, my);
        g.drawString(font, "KLJOVA", 10 - slide, y2 - 11 + shake, 0xFFFFFFFF);
        String n = mob.getType().getDescription().getString().toUpperCase() + " " + "\u2605".repeat(foe.stars());
        g.drawString(font, n, width - 10 - font.width(n) + slide, y2 - 11 + shake, 0xFFFFD700);
        if (t > 250) {
            float k = 4 + Math.max(0, (500 - t) / 40f);
            g.pose().pushPose();
            g.pose().translate(width / 2f + shake, y1 + h / 2f, 300);
            g.pose().mulPose(Axis.ZP.rotationDegrees(-8));
            g.pose().scale(k, k, 1);
            g.drawCenteredString(font, "VS", 1, -3, 0xFF000000);
            g.drawCenteredString(font, "VS", 0, -4, 0xFFFFE030);
            g.pose().popPose();
        }
        if (t < 120 || t > 300 && t < 370) g.fill(0, 0, width, height, 0x55FFFFFF);
        if (buttonsReady()) {
            button(g, width / 2 - 125, friendly ? "PLAY FOR GOLD" : "ACCEPT DUEL", 0xFF2E9E4F, mx, my);
            button(g, width / 2 + 5, friendly ? "NOT NOW" : "FIGHT ME!", 0xFFB0302A, mx, my);
        }
    }
    private void button(GuiGraphics g, int x, String label, int color, int mx, int my) {
        boolean hover = mx >= x && mx < x + 120 && my >= height - 30 && my < height - 8;
        int grow = hover ? 2 : 0, y = height - 30;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x - grow - 2, y - grow - 2, x + 122 + grow, y + 24 + grow, hover ? 0xFFFFE030 : 0xFF101010);
        g.fill(x - grow, y - grow, x + 120 + grow, y + 22 + grow, color);
        g.fill(x - grow, y - grow, x + 120 + grow, y + 6, 0x33FFFFFF);
        g.drawCenteredString(font, label, x + 60, y + 7, 0xFFFFFFFF);
        g.pose().popPose();
    }
}
