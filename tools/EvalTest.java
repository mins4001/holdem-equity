package com.mins.holdem;

import java.util.Random;

/** PC 시험: 알려진 승률과 족보 비교 */
public class EvalTest {
    static int c(String s) { return Eval.RANKS.indexOf(s.charAt(0)) * 4 + "shdc".indexOf(s.charAt(1)); }
    static int[] cs(String s) { String[] p = s.trim().isEmpty() ? new String[0] : s.trim().split(" "); int[] r = new int[p.length]; for (int i = 0; i < p.length; i++) r[i] = c(p[i]); return r; }
    static void eq(String hole, String board, int opp, double expect) {
        double e = Eval.equity(cs(hole), cs(board), opp, 200000, new Random(7)) * 100;
        System.out.printf("%-6s %-15s 상대%d  %.1f%% (알려진 값 %.1f%%) %s%n", hole, board, opp, e, expect, Math.abs(e - expect) < 1.0 ? "OK" : "확인 필요");
    }
    static void hand(String s, String name) {
        int[] x = cs(s);
        String got = Eval.NAMES[Eval.category(Eval.score(x, x.length))];
        System.out.printf("%-22s → %s %s%n", s, got, got.equals(name) ? "OK" : "틀림(기대 " + name + ")");
    }
    public static void main(String[] a) {
        eq("As Ah", "", 1, 85.2); eq("7s 2h", "", 1, 34.6); eq("As Ks", "", 1, 67.0);
        eq("As Ah", "", 3, 64.0); eq("Jh Th", "", 1, 57.5);
        hand("As Ks Qs Js Ts 2d 3c", "스트레이트 플러시"); hand("As 2s 3s 4s 5s Kd Kc", "스트레이트 플러시");
        hand("9h 9d 9s 9c 2d 3c 4h", "포카드"); hand("9h 9d 9s 2c 2d 3c 3h", "풀하우스"); hand("9h 9d 9s 8c 8d 8h 3h", "풀하우스");
        hand("2h 7h 9h Jh Kh Ad Ac", "플러시"); hand("Ad 2c 3h 4s 5d 9c Jc", "스트레이트"); hand("Th Jd Qs Kc Ad 2c 2d", "스트레이트");
        hand("7h 7d 7s Kc 2d 3c 9h", "트리플"); hand("7h 7d Ks Kc 2d 2c 9h", "투 페어"); hand("7h 7d Ks Qc 2d 4c 9h", "원 페어");
        hand("Kh Qs 3c 3s 9h Th Td", "투 페어");
        int[] a1 = cs("Ah Ad Kc Kd 2s 3s 4c"), a2 = cs("Ah Ad Qc Qd 2s 3s 4c");
        System.out.println("AAKK > AAQQ: " + (Eval.score(a1, 7) > Eval.score(a2, 7) ? "OK" : "틀림"));
        int[] w = cs("Ac 2d 3h 4s 5c Kd Qd"), s6 = cs("2c 3d 4h 5s 6c Kd Qd");
        System.out.println("6-하이 스트레이트 > A-5 스트레이트: " + (Eval.score(s6, 7) > Eval.score(w, 7) ? "OK" : "틀림"));
    }
}
