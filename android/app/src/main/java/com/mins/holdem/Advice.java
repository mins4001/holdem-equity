package com.mins.holdem;

/**
 * 베팅 추천: 승률 · 팟 · 콜 금액 · 내 칩으로 간단한 규칙에 따라 정해요(최적 전략 계산기는 아님).
 * - 받을 베팅이 있으면: 승률 < 필요 승률(콜 ÷ (팟+콜)) → 폴드 / 아주 강하면 레이즈 / 아니면 콜
 * - 받을 베팅이 없으면: 아주 강함 → 팟의 2/3 벳 / 꽤 강함 → 팟의 1/2 벳 / 그 외 체크
 * 「아주 강함」·「꽤 강함」 기준은 인원수 평균 승률에서 남은 몫의 35%·12%를 더한 값
 *   (1명: 67.5%·56%, 2명: 56.7%·41.3%, 4명: 48%·29.6%). 처음엔 45%·20%였는데 여럿일 때 거의 늘 체크가 나와 낮춤
 *
 * 프리플랍은 승률 대신 시작 패 점수(Chen 공식)로 정해요. 상대 전원이 끝까지 따라온다고 친 무작위 승률은
 * 여럿일 때 너무 낮아(4명이면 AKs도 31%) 블라인드만 받아도 거의 다 폴드가 나왔어요.
 * - 싸면(필요 승률 42% 이하): 10점↑(TT, AK, AQs, KQs…) 레이즈, 7점↑ 콜
 * - 팟만 한 레이즈(50% 이하)까지: 12점↑(JJ+, AKs) 레이즈, 8점↑ 콜
 * - 그보다 비싸거나 올인: 16점↑(KK+) 레이즈, 12점↑ 콜, 나머지 폴드
 * - 5~6점은 페어·같은 무늬만: 상대 2명 이상이고 아주 싸면(38% 이하) 콜 → 블라인드만 받을 때 전체 패의 약 25%를 침
 * - 무작위 승률로도 팟 오즈가 맞으면 최소 콜. 상대 1명이면 1점 느슨하게
 */
final class Advice {
    static final int GREEN = 0xFF5BD68A, YELLOW = 0xFFE9C46A, RED = 0xFFFF6B6B, GREY = 0xFFCFE0D8;

    final String text;
    final int color;

    private Advice(String t, int c) { text = t; color = c; }

    static double strong(int opp) { double b = 1.0 / (opp + 1); return b + (1 - b) * 0.35; }
    static double value(int opp) { double b = 1.0 / (opp + 1); return b + (1 - b) * 0.12; }

    /** pot·call·stack은 원 단위, 모르면 -1. 팟을 모르면 null. hole이 있고 boardN==0이면 프리플랍 규칙 */
    static Advice of(double eq, int opp, long pot, long call, long stack, int[] hole, int boardN) {
        if (pot <= 0) return null;
        if (hole != null && hole.length == 2 && boardN == 0) return preflop(eq, opp, pot, call, stack, hole);
        return of(eq, opp, pot, call, stack);
    }

    static Advice of(double eq, int opp, long pot, long call, long stack) {
        if (pot <= 0) return null;
        if (call > 0) {
            if (stack > 0 && call >= stack) call = stack;
            double need = call / (double) (pot + call);
            if (eq < need) return new Advice("폴드 추천 · 필요 승률 " + pct(need), RED);
            if (eq >= strong(opp) && (stack <= 0 || stack > call)) {
                long raise = call + Parse.round2(Math.round((pot + call) * 0.75));
                return bet("레이즈 ", raise, stack, "", GREEN);
            }
            return new Advice("콜 " + Parse.won(call) + " · 필요 승률 " + pct(need), YELLOW);
        }
        if (eq >= strong(opp)) return bet("벳 ", Parse.round2(pot * 2 / 3), stack, " (팟 2/3)", GREEN);
        if (eq >= value(opp)) return bet("벳 ", Parse.round2(pot / 2), stack, " (팟 1/2)", GREEN);
        return new Advice("체크 추천 · 벳 기준 승률 " + pct(value(opp)), GREY);
    }

    /** Chen 공식 시작 패 점수(AA 20 … 72o -1). 카드 = 랭크(0=2 … 12=A)×4 + 무늬 */
    static int chen(int a, int b) {
        int hi = Math.max(a / 4, b / 4), lo = Math.min(a / 4, b / 4);
        double s = hi == 12 ? 10 : hi == 11 ? 8 : hi == 10 ? 7 : hi == 9 ? 6 : (hi + 2) / 2.0;
        if (hi == lo) return (int) Math.ceil(Math.max(5, s * 2));
        if (a % 4 == b % 4) s += 2;
        int gap = hi - lo - 1;
        s -= gap == 0 ? 0 : gap == 1 ? 1 : gap == 2 ? 2 : gap == 3 ? 4 : 5;
        if (gap <= 1 && hi < 10) s += 1;
        return (int) Math.ceil(s);
    }

    static String grade(int sc) {
        return sc >= 12 ? "최상급" : sc >= 10 ? "강함" : sc >= 7 ? "괜찮음" : sc >= 5 ? "투기용" : "약함";
    }

    private static Advice preflop(double eq, int opp, long pot, long call, long stack, int[] hole) {
        int sc = chen(hole[0], hole[1]) + (opp <= 1 ? 1 : 0);
        String g = " · 시작 패 " + grade(sc);
        if (call <= 0) {
            if (sc >= 10) return bet("레이즈 ", Parse.round2(pot), stack, g, GREEN);
            return new Advice("체크" + g, GREY);
        }
        if (stack > 0 && call >= stack) call = stack;
        boolean allIn = stack > 0 && call >= stack;
        double need = call / (double) (pot + call);
        boolean raise = !allIn && (sc >= 16 || (sc >= 12 && need <= 0.5) || (sc >= 10 && need <= 0.42));
        if (raise) return bet("레이즈 ", call + Parse.round2(pot + call), stack, g, GREEN);
        boolean play = sc >= 12
                || (sc >= 8 && need <= 0.5)
                || (sc >= 7 && need <= 0.42)
                || (sc >= 5 && opp >= 2 && need <= 0.38 && (hole[0] / 4 == hole[1] / 4 || hole[0] % 4 == hole[1] % 4))
                || eq >= need;
        if (!play) return new Advice("폴드 추천" + g, RED);
        return new Advice((allIn ? "올인 콜 " : "콜 ") + Parse.won(call) + g, sc >= 10 ? GREEN : YELLOW);
    }

    private static Advice bet(String what, long amt, long stack, String note, int color) {
        if (stack > 0 && amt >= stack * 0.8) return new Advice("올인 " + Parse.won(stack), color);
        return new Advice(what + Parse.won(amt) + note, color);
    }

    private static String pct(double v) { return Math.round(v * 100) + "%"; }
}
