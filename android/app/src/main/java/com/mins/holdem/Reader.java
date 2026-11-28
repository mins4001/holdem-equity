package com.mins.holdem;

import java.util.ArrayList;
import java.util.List;

/**
 * 포커 앱 화면에서 내 카드 2장 · 공개 카드 5장 · 남은 상대 인원을 읽어요.
 * 자리 좌표는 대표님 휴대폰 세로 화면(1080×2340) 기준 비율이에요. 안드로이드와 무관한 순수 자바라 PC에서도 시험할 수 있어요(tools/ReaderTest).
 */
final class Reader {
    interface Pix { int w(); int h(); int rgb(int x, int y); }

    static final int RW = 1080, RH = 2340;
    static final int[][] BOARD = {{193, 897, 331, 1060}, {335, 897, 466, 1060}, {478, 897, 604, 1060}, {617, 897, 745, 1060}, {756, 897, 888, 1060}};
    static final int[][] HAND = {{568, 1626, 708, 1835}, {715, 1626, 855, 1835}};
    static final String SUITS = "shdc", SUIT_SYM = "♠♥♦♣";
    static final int GW = 8, GH = 11, SG = 9;
    static final float RANK_TH = 0.2f, FONT_TH = 0.25f, FONT_MARGIN = 0.05f;

    /** 카드 한 장의 읽은 결과 */
    static final class Slot {
        boolean present, red;
        float[] rankSig, suitSig;
        int suit = -1;
        char rank;            // 0이면 아직 모름(글자 인식 필요)
        int gx0, gy0, gx1, gy1; // 화면 좌표의 숫자 영역
        byte[] glyph; int glyphW, glyphH; // 숫자 잉크(글자 인식용)
        int card() { return rank == 0 || suit < 0 ? -1 : Eval.RANKS.indexOf(rank) * 4 + suit; }
        String label() { return (rank == 0 ? "?" : rank == 'T' ? "10" : String.valueOf(rank)) + (suit < 0 ? "?" : String.valueOf(SUIT_SYM.charAt(suit))); }
    }

    static final class Result {
        final Slot[] hand = new Slot[2], board = new Slot[5];
        int opponents;
    }

    static final class Tpl {
        final char rank; final float[] sig;
        Tpl(char r, float[] s) { rank = r; sig = s; }
    }

    final List<Tpl> ranks = new ArrayList<>(), suits = new ArrayList<>(), handFont = new ArrayList<>();

    Reader() {
        for (String s : Seeds.RANKS) ranks.add(decode(s));
        for (String s : Seeds.SUITS) suits.add(decode(s));
        for (String s : Seeds.HAND_FONT) handFont.add(decode(s));
    }

    Result read(Pix p) {
        Result res = new Result();
        float sx = p.w() / (float) RW, sy = p.h() / (float) RH;
        for (int i = 0; i < 2; i++) res.hand[i] = card(p, HAND[i], sx, sy, true);
        for (int i = 0; i < 5; i++) res.board[i] = card(p, BOARD[i], sx, sy, false);
        res.opponents = countBacks(p, sx, sy);
        return res;
    }

    // ---------- 카드 한 장 ----------
    private Slot card(Pix p, int[] r, float sx, float sy, boolean hand) {
        Slot s = new Slot();
        int x0 = Math.round(r[0] * sx), y0 = Math.round(r[1] * sy), x1 = Math.round(r[2] * sx), y1 = Math.round(r[3] * sy);
        int w = x1 - x0, h = y1 - y0;
        // 카드가 놓였나: 위쪽 흰 띠(숫자 오른쪽)가 대부분 흰색
        int white = 0, tot = 0;
        for (int y = y0 + h / 20; y < y0 + h / 4; y += 2)
            for (int x = x0 + w / 2; x < x1 - w / 10; x += 2) { tot++; if (isWhite(p.rgb(x, y))) white++; }
        if (tot == 0 || white < tot * 0.55f) return s;

        // 왼쪽 위 모서리에서 잉크(빨강·검정) 덩어리 찾기
        int rw = Math.round(w * 0.42f), rh = Math.round(h * 0.62f);
        byte[] m = new byte[rw * rh]; // 1 빨강, 2 검정
        for (int y = 0; y < rh; y++) for (int x = 0; x < rw; x++) m[y * rw + x] = (byte) ink(p.rgb(x0 + x, y0 + y));
        float area = sx * sy;
        List<int[]> cs = comps(m, rw, rh, Math.max(6, Math.round(25 * area)));
        cs.removeIf(c -> c[0] == 0 && c[1] == 0 && c[4] < 80 * area); // 둥근 모서리 그림자
        cs.removeIf(c -> c[3] - c[1] > rh * 0.45f);                   // 옆 카드 그림자 같은 긴 세로줄
        int[] anchor = null;
        for (int[] c : cs) if (c[4] >= 80 * area && (anchor == null || c[1] < anchor[1])) anchor = c;
        if (anchor == null) return s;
        int ah = anchor[3] - anchor[1] + 1;
        int[] rk = {anchor[0], anchor[1], anchor[2], anchor[3]};
        for (int[] c : cs) {
            if (c == anchor || c[4] < 80 * area) continue;
            int ov = Math.min(c[3], anchor[3]) - Math.max(c[1], anchor[1]);
            if (ov > ah / 2) grow(rk, c);
        }
        // 8처럼 위아래가 가늘게 이어진 숫자가 두 조각으로 갈라지면: 숫자 높이(카드 높이의 약 24%)가 찰 때까지 바로 아래 조각을 붙임
        float want = h * 0.235f;
        while (rk[3] - rk[1] + 1 < want * 0.75f) {
            int[] next = null;
            for (int[] c : cs) {
                if (c[1] <= rk[3] || c[4] < 25 * area) continue;
                boolean xov = Math.min(c[2], rk[2]) - Math.max(c[0], rk[0]) > (rk[2] - rk[0]) / 3;
                if (xov && c[1] - rk[3] < want * 0.15f && (next == null || c[1] < next[1])) next = c;
            }
            if (next == null || next[3] - rk[1] + 1 > want * 1.3f) break;
            grow(rk, next);
        }
        int rkh = rk[3] - rk[1] + 1;
        int[] su = null;
        for (int[] c : cs) {
            if (c[1] <= rk[3] || c[1] > rk[3] + rkh * 1.2f) continue;
            if (su == null) su = new int[]{c[0], c[1], c[2], c[3]}; else grow(su, c);
        }
        int red = 0, dark = 0;
        for (int y = rk[1]; y <= rk[3]; y++) for (int x = rk[0]; x <= rk[2]; x++) {
            if (m[y * rw + x] == 1) red++; else if (m[y * rw + x] == 2) dark++;
        }
        s.present = true;
        s.red = red > dark;
        s.rankSig = sig(m, rw, rk, GW, GH);
        s.gx0 = x0 + rk[0]; s.gy0 = y0 + rk[1]; s.gx1 = x0 + rk[2]; s.gy1 = y0 + rk[3];
        s.glyphW = rk[2] - rk[0] + 1; s.glyphH = rk[3] - rk[1] + 1;
        s.glyph = new byte[s.glyphW * s.glyphH];
        for (int y = 0; y < s.glyphH; y++) for (int x = 0; x < s.glyphW; x++) s.glyph[y * s.glyphW + x] = m[(rk[1] + y) * rw + rk[0] + x];
        if (su != null) { s.suitSig = sig(m, rw, su, SG, SG); s.suit = matchSuit(s.suitSig, s.red); }
        Tpl t = best(ranks, s.rankSig);
        if (t != null && dist(t.sig, s.rankSig) < RANK_TH) s.rank = t.rank;
        else if (hand) s.rank = fontGuess(s.rankSig);
        return s;
    }

    /** 내 카드 글꼴(Roboto와 거의 같음)로 만든 13개 모양: 가장 가까운 숫자가 둘째보다 충분히 가까울 때만 인정 */
    private char fontGuess(float[] g) {
        char b1 = 0; float d1 = Float.MAX_VALUE, d2 = Float.MAX_VALUE;
        for (Tpl t : handFont) {
            float d = dist(t.sig, g);
            if (d < d1) { if (t.rank != b1) d2 = d1; d1 = d; b1 = t.rank; }
            else if (d < d2 && t.rank != b1) d2 = d;
        }
        return d1 < FONT_TH && d2 - d1 >= FONT_MARGIN ? b1 : 0;
    }

    private int matchSuit(float[] g, boolean red) {
        float bd = Float.MAX_VALUE; int bs = -1;
        for (Tpl t : suits) {
            int si = SUITS.indexOf(t.rank);
            boolean tr = si == 1 || si == 2;
            if (tr != red) continue;
            float d = dist(t.sig, g);
            if (d < bd) { bd = d; bs = si; }
        }
        return bs;
    }

    /** 흰 바탕 검은 글자 그림 전체의 모양(글꼴로 기준 모양을 만들 때 씀) */
    static float[] imageSig(Pix p) {
        int w = p.w(), h = p.h();
        byte[] m = new byte[w * h];
        int[] b = {w, h, -1, -1};
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = p.rgb(x, y);
            if (((c >> 16) & 255) + ((c >> 8) & 255) + (c & 255) < 384) {
                m[y * w + x] = 2;
                b[0] = Math.min(b[0], x); b[1] = Math.min(b[1], y); b[2] = Math.max(b[2], x); b[3] = Math.max(b[3], y);
            }
        }
        return b[2] < 0 ? null : sig(m, w, b, GW, GH);
    }

    static Tpl best(List<Tpl> l, float[] g) {
        Tpl b = null; float bd = Float.MAX_VALUE;
        for (Tpl t : l) { float d = dist(t.sig, g); if (d < bd) { bd = d; b = t; } }
        return b;
    }

    /** 칸별 잉크 비율의 상관(획 굵기 차이에 덜 민감) + 가로세로비 차이. 0이면 같음 */
    static float dist(float[] a, float[] b) {
        if (a.length != b.length) return Float.MAX_VALUE;
        int n = a.length - 1;
        double ma = 0, mb = 0;
        for (int i = 0; i < n; i++) { ma += a[i]; mb += b[i]; }
        ma /= n; mb /= n;
        double sab = 0, saa = 0, sbb = 0;
        for (int i = 0; i < n; i++) { double x = a[i] - ma, y = b[i] - mb; sab += x * y; saa += x * x; sbb += y * y; }
        double r = sab / Math.sqrt(saa * sbb + 1e-9);
        return (float) ((1 - r) / 2 + 0.5 * Math.abs(a[n] - b[n]));
    }

    /** 덩어리 상자 안을 gw×gh 칸으로 나눈 잉크 비율 + 마지막 칸은 가로/세로 */
    static float[] sig(byte[] m, int rw, int[] b, int gw, int gh) {
        int w = b[2] - b[0] + 1, h = b[3] - b[1] + 1;
        float[] ink = new float[gw * gh + 1];
        int[] tot = new int[gw * gh];
        for (int y = b[1]; y <= b[3]; y++) for (int x = b[0]; x <= b[2]; x++) {
            int cell = ((y - b[1]) * gh / h) * gw + (x - b[0]) * gw / w;
            tot[cell]++;
            if (m[y * rw + x] != 0) ink[cell]++;
        }
        for (int i = 0; i < tot.length; i++) ink[i] = tot[i] == 0 ? 0 : ink[i] / tot[i];
        ink[gw * gh] = w / (float) h;
        return ink;
    }

    private static void grow(int[] b, int[] c) {
        b[0] = Math.min(b[0], c[0]); b[1] = Math.min(b[1], c[1]); b[2] = Math.max(b[2], c[2]); b[3] = Math.max(b[3], c[3]);
    }

    /** 4방향 연결 덩어리: {minx, miny, maxx, maxy, 크기} */
    static List<int[]> comps(byte[] m, int w, int h, int minSize) {
        List<int[]> out = new ArrayList<>();
        boolean[] seen = new boolean[w * h];
        int[] st = new int[w * h];
        for (int i = 0; i < w * h; i++) {
            if (m[i] == 0 || seen[i]) continue;
            int sp = 0, n = 0, x0 = w, y0 = h, x1 = 0, y1 = 0;
            st[sp++] = i; seen[i] = true;
            while (sp > 0) {
                int k = st[--sp], x = k % w, y = k / w;
                n++;
                if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y;
                if (x > 0 && m[k - 1] != 0 && !seen[k - 1]) { seen[k - 1] = true; st[sp++] = k - 1; }
                if (x < w - 1 && m[k + 1] != 0 && !seen[k + 1]) { seen[k + 1] = true; st[sp++] = k + 1; }
                if (y > 0 && m[k - w] != 0 && !seen[k - w]) { seen[k - w] = true; st[sp++] = k - w; }
                if (y < h - 1 && m[k + w] != 0 && !seen[k + w]) { seen[k + w] = true; st[sp++] = k + w; }
            }
            if (n >= minSize) out.add(new int[]{x0, y0, x1, y1, n});
        }
        return out;
    }

    static boolean isWhite(int c) {
        return ((c >> 16) & 255) > 200 && ((c >> 8) & 255) > 200 && (c & 255) > 200;
    }

    /** 1 빨강 · 2 검정 · 0 없음 */
    static int ink(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        if (r > 150 && g < 110 && b < 110) return 1;
        if (Math.max(r, Math.max(g, b)) < 120) return 2;
        return 0;
    }

    // ---------- 상대 인원: 아바타 옆 카드 뒷면 아이콘(연보라 회색) 개수 ----------
    private int countBacks(Pix p, float sx, float sy) {
        int step = Math.max(2, Math.round(4 * sx));
        int gw = p.w() / step, gh = Math.round(1500 * sy) / step; // 내 자리 위쪽만
        byte[] m = new byte[gw * gh];
        for (int y = 0; y < gh; y++) for (int x = 0; x < gw; x++) {
            int c = p.rgb(x * step, y * step);
            int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
            if (Math.abs(r - 135) < 16 && Math.abs(g - 146) < 16 && Math.abs(b - 177) < 16) m[y * gw + x] = 1;
        }
        float cellPx = step * step;
        int n = 0;
        for (int[] c : comps(m, gw, gh, Math.max(4, Math.round(700 * sx * sy / cellPx)))) {
            int bw = (c[2] - c[0] + 1) * step, bh = (c[3] - c[1] + 1) * step;
            if (bw < 120 * sx && bh < 140 * sy) n++;
        }
        return n;
    }

    // ---------- 모양 저장 ----------
    static String encode(char label, float[] g) {
        StringBuilder b = new StringBuilder().append(label).append('|').append(Math.round(g[g.length - 1] * 1000)).append('|');
        for (int i = 0; i < g.length - 1; i++) b.append((char) ('a' + Math.min(25, Math.round(g[i] * 25))));
        return b.toString();
    }

    static Tpl decode(String s) {
        String[] f = s.split("\\|");
        float[] g = new float[f[2].length() + 1];
        for (int i = 0; i < f[2].length(); i++) g[i] = (f[2].charAt(i) - 'a') / 25f;
        g[g.length - 1] = Integer.parseInt(f[1]) / 1000f;
        return new Tpl(f[0].charAt(0), g);
    }
}
