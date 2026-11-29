package com.mins.holdem;

import java.util.Random;

/** PC 시험: 프리플랍 추천(시작 패 점수) — 상대 4명, 팟 7만 · 콜 4만 같은 실제 화면 숫자로 */
public class AdviceTest {
    static int c(String s) { return Eval.RANKS.indexOf(s.charAt(0)) * 4 + "shdc".indexOf(s.charAt(1)); }
    static void run(String h, int opp, long pot, long call, long stack) {
        int[] hole = {c(h.substring(0, 2)), c(h.substring(3, 5))};
        double eq = Eval.equity(hole, new int[0], opp, 20000, new Random(3));
        Advice a = Advice.of(eq, opp, pot, call, stack, hole, 0), old = Advice.of(eq, opp, pot, call, stack);
        System.out.printf("%-6s 상대%d 팟%-4s 콜%-4s 점수%3d 승률%5.1f%% | 새: %-26s | 예전: %s%n", h, opp, Parse.won(pot), call > 0 ? Parse.won(call) : "-",
                Advice.chen(hole[0], hole[1]), eq * 100, a.text, old.text);
    }
    public static void main(String[] x) {
        String[] hs = {"As Ah", "Ks Kh", "Js Jh", "As Ks", "Ah Kd", "Ts Th", "Qs Js", "As 9s", "Kh Jd", "Qh Ts", "7s 7h", "8s 7s", "5s 5h", "Ah 7d", "Kh 9d", "Qd 4d", "Jh 3c", "7s 2h"};
        System.out.println("── 블라인드만 받는 상황(팟 7만, 콜 4만, 칩 100만) ──");
        for (String h : hs) run(h, 4, 70000, 40000, 1000000);
        System.out.println("── 큰 레이즈(팟 20만, 콜 30만) ──");
        for (String h : hs) run(h, 4, 200000, 300000, 1000000);
        System.out.println("── 받을 베팅 없음(팟 7만) ──");
        for (String h : new String[]{"As Ks", "Ts Th", "8s 7s", "7s 2h"}) run(h, 4, 70000, 0, 1000000);
        System.out.println("── 1:1 (팟 7만, 콜 4만) ──");
        for (String h : new String[]{"Kh 9d", "Ah 7d", "Qd 4d", "7s 2h"}) run(h, 1, 70000, 40000, 1000000);
        System.out.println("── 올인 받음(콜 = 내 칩 50만) ──");
        for (String h : new String[]{"As Ah", "Ah Kd", "Ts Th", "8s 7s"}) run(h, 3, 200000, 500000, 500000);
    }
}
