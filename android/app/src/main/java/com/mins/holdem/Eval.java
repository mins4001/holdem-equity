package com.mins.holdem;

import java.util.Random;

/** 7장 족보 점수 + 승률(몬테카를로, 리버·상대 1명이면 정확 계산). 카드 = 랭크(0=2 … 12=A)×4 + 무늬(0♠ 1♥ 2♦ 3♣) */
final class Eval {
    static final String RANKS = "23456789TJQKA";
    static final String[] NAMES = {"하이카드", "원 페어", "투 페어", "트리플", "스트레이트", "플러시", "풀하우스", "포카드", "스트레이트 플러시"};

    private Eval() {}

    static int category(int score) { return score >>> 20; }

    /** 높을수록 강한 점수: 족보(4비트) << 20 | 키커 5개(각 4비트) */
    static int score(int[] c, int n) {
        int[] cnt = new int[13];
        int[] sm = new int[4];
        int all = 0;
        for (int i = 0; i < n; i++) {
            int r = c[i] >> 2, s = c[i] & 3;
            cnt[r]++;
            sm[s] |= 1 << r;
            all |= 1 << r;
        }
        int flush = -1;
        for (int s = 0; s < 4; s++) if (Integer.bitCount(sm[s]) >= 5) flush = s;
        if (flush >= 0) {
            int sf = straightHigh(sm[flush]);
            if (sf >= 0) return (8 << 20) | sf;
        }
        int quad = -1, t1 = -1, t2 = -1, p1 = -1, p2 = -1;
        for (int r = 12; r >= 0; r--) {
            if (cnt[r] == 4) quad = r;
            else if (cnt[r] == 3) { if (t1 < 0) t1 = r; else if (t2 < 0) t2 = r; }
            else if (cnt[r] == 2) { if (p1 < 0) p1 = r; else if (p2 < 0) p2 = r; }
        }
        if (quad >= 0) return (7 << 20) | pack(quad, top(all & ~(1 << quad), 1));
        if (t1 >= 0 && (t2 >= 0 || p1 >= 0)) return (6 << 20) | (t1 << 4) | Math.max(t2, p1);
        if (flush >= 0) return (5 << 20) | top(sm[flush], 5);
        int st = straightHigh(all);
        if (st >= 0) return (4 << 20) | st;
        if (t1 >= 0) return (3 << 20) | pack(t1, top(all & ~(1 << t1), 2));
        if (p2 >= 0) return (2 << 20) | (p1 << 8) | (p2 << 4) | top(all & ~(1 << p1) & ~(1 << p2), 1);
        if (p1 >= 0) return (1 << 20) | pack(p1, top(all & ~(1 << p1), 3));
        return top(all, 5);
    }

    private static int pack(int hi, int rest) { return (hi << 16) | rest; }

    /** 마스크에서 높은 랭크 k개를 4비트씩 */
    private static int top(int mask, int k) {
        int v = 0, got = 0;
        for (int r = 12; r >= 0 && got < k; r--) if ((mask >> r & 1) != 0) { v = (v << 4) | r; got++; }
        return v << (4 * (k - got));
    }

    /** 스트레이트 최고 카드(A-5는 3), 없으면 -1 */
    private static int straightHigh(int mask) {
        int m = (mask << 1) | (mask >> 12 & 1);
        for (int hi = 13; hi >= 4; hi--) if ((m >> (hi - 4) & 0x1F) == 0x1F) return hi - 1;
        return -1;
    }

    /** 내 승률(무승부는 나눠서) 0~1 */
    static double equity(int[] hole, int[] board, int opp, int iters, Random rnd) {
        opp = Math.max(1, Math.min(8, opp));
        boolean[] used = new boolean[52];
        for (int c : hole) used[c] = true;
        for (int c : board) used[c] = true;
        int[] deck = new int[52 - hole.length - board.length];
        int d = 0;
        for (int c = 0; c < 52; c++) if (!used[c]) deck[d++] = c;
        int[] me = new int[7], op = new int[7];
        me[0] = hole[0]; me[1] = hole[1];
        for (int i = 0; i < board.length; i++) { me[2 + i] = board[i]; op[2 + i] = board[i]; }
        int need = 5 - board.length;

        if (need == 0 && opp == 1) {
            int mine = score(me, 7);
            double win = 0; int n = 0;
            for (int i = 0; i < deck.length; i++) for (int j = i + 1; j < deck.length; j++) {
                op[0] = deck[i]; op[1] = deck[j];
                int o = score(op, 7);
                win += mine > o ? 1 : mine == o ? 0.5 : 0;
                n++;
            }
            return win / n;
        }

        int pick = need + 2 * opp;
        double win = 0;
        for (int it = 0; it < iters; it++) {
            for (int i = 0; i < pick; i++) {
                int j = i + rnd.nextInt(deck.length - i);
                int t = deck[i]; deck[i] = deck[j]; deck[j] = t;
            }
            for (int i = 0; i < need; i++) { me[2 + board.length + i] = deck[i]; op[2 + board.length + i] = deck[i]; }
            int mine = score(me, 7);
            int best = -1, ties = 0;
            boolean lose = false;
            for (int k = 0; k < opp; k++) {
                op[0] = deck[need + 2 * k]; op[1] = deck[need + 2 * k + 1];
                int o = score(op, 7);
                if (o > mine) { lose = true; break; }
                if (o == mine) ties++;
                best = Math.max(best, o);
            }
            if (!lose) win += 1.0 / (ties + 1);
        }
        return win / iters;
    }
}
