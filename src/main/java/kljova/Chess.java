package kljova;
import java.util.*;

/** Board: index 0 = a8, 63 = h1. Uppercase = white. */
public class Chess {
    public char[] b = new char[64];
    public boolean white = true;
    public int castle, ep = -1, half;
    public record Move(int from, int to, char promo) {}
    private static final int[][] N = {{1,2},{2,1},{-1,2},{-2,1},{1,-2},{2,-1},{-1,-2},{-2,-1}};
    private static final int[][] K = {{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}};
    private static final Random R = new Random();

    public static Chess fen(String f) {
        Chess c = new Chess(); String[] p = f.split(" "); int i = 0;
        for (char ch : p[0].toCharArray()) {
            if (ch == '/') continue;
            if (Character.isDigit(ch)) for (int k = 0; k < ch - '0'; k++) c.b[i++] = '.';
            else c.b[i++] = ch;
        }
        c.white = p[1].equals("w");
        for (char ch : p[2].toCharArray()) { int x = "KQkq".indexOf(ch); if (x >= 0) c.castle |= 1 << x; }
        return c;
    }
    public static Chess start() { return fen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"); }
    public Chess copy() { Chess c = new Chess(); c.b = b.clone(); c.white = white; c.castle = castle; c.ep = ep; c.half = half; return c; }
    static boolean own(char p, boolean w) { return p != '.' && Character.isUpperCase(p) == w; }
    static boolean on(int r, int c) { return r >= 0 && r < 8 && c >= 0 && c < 8; }

    public boolean attacked(int s, boolean byWhite) {
        int r = s / 8, c = s % 8;
        int pr = r + (byWhite ? 1 : -1);
        for (int dc : new int[]{-1, 1}) if (on(pr, c + dc) && b[pr * 8 + c + dc] == (byWhite ? 'P' : 'p')) return true;
        for (int[] d : N) if (on(r + d[0], c + d[1]) && b[(r + d[0]) * 8 + c + d[1]] == (byWhite ? 'N' : 'n')) return true;
        for (int[] d : K) {
            int y = r + d[0], x = c + d[1], dist = 1;
            boolean diag = d[0] != 0 && d[1] != 0;
            while (on(y, x)) {
                char p = b[y * 8 + x];
                if (p != '.') {
                    if (own(p, byWhite)) {
                        char t = Character.toLowerCase(p);
                        if (t == 'q' || t == (diag ? 'b' : 'r') || (t == 'k' && dist == 1)) return true;
                    }
                    break;
                }
                y += d[0]; x += d[1]; dist++;
            }
        }
        return false;
    }
    public boolean inCheck(boolean w) {
        for (int i = 0; i < 64; i++) if (b[i] == (w ? 'K' : 'k')) return attacked(i, !w);
        return false;
    }
    private void add(List<Move> l, int f, int t) {
        if (Character.toLowerCase(b[f]) == 'p' && (t < 8 || t >= 56)) for (char q : "qrbn".toCharArray()) l.add(new Move(f, t, q));
        else l.add(new Move(f, t, ' '));
    }
    public List<Move> moves() {
        List<Move> l = new ArrayList<>();
        for (int s = 0; s < 64; s++) {
            char p = b[s]; if (!own(p, white)) continue;
            int r = s / 8, c = s % 8; char t = Character.toLowerCase(p);
            if (t == 'p') {
                int d = white ? -1 : 1, y = r + d;
                if (!on(y, c)) continue;
                if (b[y * 8 + c] == '.') {
                    add(l, s, y * 8 + c);
                    if (r == (white ? 6 : 1) && b[(y + d) * 8 + c] == '.') add(l, s, (y + d) * 8 + c);
                }
                for (int dc : new int[]{-1, 1}) if (on(y, c + dc)) {
                    int to = y * 8 + c + dc;
                    if (own(b[to], !white) || to == ep) add(l, s, to);
                }
            } else if (t == 'n' || t == 'k') {
                for (int[] d : t == 'n' ? N : K) {
                    int y = r + d[0], x = c + d[1];
                    if (on(y, x) && !own(b[y * 8 + x], white)) add(l, s, y * 8 + x);
                }
                if (t == 'k' && s == (white ? 60 : 4) && !attacked(s, !white)) {
                    int bit = white ? 0 : 2; char rook = white ? 'R' : 'r';
                    if ((castle >> bit & 1) != 0 && b[s+1] == '.' && b[s+2] == '.' && b[s+3] == rook && !attacked(s+1, !white)) add(l, s, s + 2);
                    if ((castle >> (bit+1) & 1) != 0 && b[s-1] == '.' && b[s-2] == '.' && b[s-3] == '.' && b[s-4] == rook && !attacked(s-1, !white)) add(l, s, s - 2);
                }
            } else for (int[] d : K) {
                boolean diag = d[0] != 0 && d[1] != 0;
                if (t == 'r' && diag || t == 'b' && !diag) continue;
                for (int y = r + d[0], x = c + d[1]; on(y, x); y += d[0], x += d[1]) {
                    if (own(b[y * 8 + x], white)) break;
                    add(l, s, y * 8 + x);
                    if (b[y * 8 + x] != '.') break;
                }
            }
        }
        l.removeIf(m -> { Chess n = copy(); n.make(m); return n.inCheck(white); });
        return l;
    }
    public void make(Move m) {
        char p = b[m.from], t = Character.toLowerCase(p);
        half = (t == 'p' || b[m.to] != '.') ? 0 : half + 1;
        if (t == 'p' && m.to == ep) b[m.to + (white ? 8 : -8)] = '.';
        b[m.to] = m.promo == ' ' ? p : (white ? Character.toUpperCase(m.promo) : m.promo);
        b[m.from] = '.';
        if (t == 'k' && Math.abs(m.to - m.from) == 2) {
            int rf = m.to > m.from ? m.from + 3 : m.from - 4, rt = (m.from + m.to) / 2;
            b[rt] = b[rf]; b[rf] = '.';
        }
        ep = (t == 'p' && Math.abs(m.to - m.from) == 16) ? (m.from + m.to) / 2 : -1;
        if (t == 'k') castle &= white ? ~3 : ~12;
        for (int sq : new int[]{m.from, m.to}) {
            if (sq == 63) castle &= ~1; if (sq == 56) castle &= ~2; if (sq == 7) castle &= ~4; if (sq == 0) castle &= ~8;
        }
        white = !white;
    }
    private int eval() {
        int s = 0;
        for (int i = 0; i < 64; i++) {
            char p = b[i]; if (p == '.') continue;
            char t = Character.toLowerCase(p);
            int v = switch (t) { case 'p' -> 100; case 'n' -> 320; case 'b' -> 330; case 'r' -> 500; case 'q' -> 900; default -> 0; };
            int center = 6 - (Math.abs(2 * (i / 8) - 7) + Math.abs(2 * (i % 8) - 7)) / 2;
            if (t == 'p' || t == 'n' || t == 'b') v += center * 6;
            s += Character.isUpperCase(p) ? v : -v;
        }
        return white ? s : -s;
    }
    private int search(int depth, int a, int beta, int q) {
        List<Move> l = moves();
        if (l.isEmpty()) return inCheck(white) ? -100000 - depth : 0;
        if (depth <= 0) {
            int e = eval();
            if (e >= beta || q == 0) return e;
            a = Math.max(a, e);
            l.removeIf(m -> b[m.to] == '.');
        }
        for (Move m : l) {
            Chess n = copy(); n.make(m);
            int v = -n.search(depth - 1, -beta, -a, depth <= 0 ? q - 1 : q);
            if (v >= beta) return v;
            a = Math.max(a, v);
        }
        return a;
    }
    
    public Move bot() { return bot(1200); }
    public Move bot(int elo) {
        if (elo < 1000) { // weak opponents: often random, otherwise one move deep
            List<Move> all = moves();
            if (R.nextInt(100) < (elo <= 200 ? 75 : 40)) return all.get(R.nextInt(all.size()));
            Collections.shuffle(all, R);
            Move top = null; int ts = Integer.MIN_VALUE;
            for (Move m : all) {
                Chess n = copy(); n.make(m);
                int v = -n.search(0, -1000000, 1000000, elo <= 200 ? 0 : 1);
                if (v > ts) { ts = v; top = m; }
            }
            return top;
        }
        List<Move> l = moves(); Collections.shuffle(l, R);
        boolean blunder = R.nextInt(100) < 8;
        Move best = null; int bs = Integer.MIN_VALUE;
        for (Move m : l) {
            Chess n = copy(); n.make(m);
            int v = -n.search(blunder ? 0 : 1, -1000000, 1000000, 4) + R.nextInt(50);
            if (v > bs) { bs = v; best = m; }
        }
        return best;
    }
    public boolean mate() { return inCheck(white) && moves().isEmpty(); }
    public boolean draw() {
        if (half >= 100 || !inCheck(white) && moves().isEmpty()) return true;
        int minor = 0;
        for (char p : b) { char t = Character.toLowerCase(p); if (t == 'p' || t == 'r' || t == 'q') return false; if (t == 'n' || t == 'b') minor++; }
        return minor <= 1;
    }
    static int value(char p) {
        return switch (Character.toLowerCase(p)) { case 'p' -> 1; case 'n', 'b' -> 3; case 'r' -> 5; case 'q' -> 9; default -> 0; };
    }
    /** White material minus black material. */
    public int material() { int s = 0; for (char p : b) s += Character.isUpperCase(p) ? value(p) : -value(p); return s; }
    public boolean mateInOne() {
        for (Move m : moves()) { Chess n = copy(); n.make(m); if (n.mate()) return true; }
        return false;
    }
    /** Called after the attacker moved: does every defence still allow mate in one? */
    public boolean forcedMate() {
        List<Move> l = moves();
        if (l.isEmpty()) return false;
        for (Move m : l) { Chess n = copy(); n.make(m); if (!n.mateInOne()) return false; }
        return true;
    }
    /** A piece is offered for less than it is worth. */
    public static boolean sacrifice(Chess before, Move m) {
        int pv = value(before.b[m.from]);
        if (pv < 3 || value(before.b[m.to]) >= pv) return false;
        Chess after = before.copy(); after.make(m);
        for (Move r : after.moves()) if (r.to == m.to) {
            if (value(after.b[r.from]) < pv) return true;
            Chess x = after.copy(); x.make(r);
            if (x.moves().stream().noneMatch(y -> y.to == m.to)) return true;
        }
        return false;
    }
    public static boolean brilliant(Chess before, Move m) {
        if (!sacrifice(before, m)) return false;
        Chess after = before.copy(); after.make(m);
        return -after.search(2, -1000000, 1000000, 4) >= before.eval() - 40;
    }
}
