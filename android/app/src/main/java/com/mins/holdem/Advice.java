package com.mins.holdem;

/**
 * 베팅 추천: 승률 · 팟 · 콜 금액 · 내 칩으로 간단한 규칙에 따라 정해요(최적 전략 계산기는 아님).
 * - 받을 베팅이 있으면: 승률 < 필요 승률(콜 ÷ (팟+콜)) → 폴드 / 아주 강하면 레이즈 / 아니면 콜
 * - 받을 베팅이 없으면: 아주 강함 → 팟의 2/3 벳 / 꽤 강함 → 팟의 1/2 벳 / 그 외 체크
 * 「아주 강함」·「꽤 강함」 기준은 인원수 평균 승률에서 남은 몫의 35%·12%를 더한 값
 *   (1명: 67.5%·56%, 2명: 56.7%·41.3%, 4명: 48%·29.6%). 처음엔 45%·20%였는데 여럿일 때 거의 늘 체크가 나와 낮춤
 */
final class Advice {
    static final int GREEN = 0xFF5BD68A, YELLOW = 0xFFE9C46A, RED = 0xFFFF6B6B, GREY = 0xFFCFE0D8;

    final String text;
    final int color;

    private Advice(String t, int c) { text = t; color = c; }

    static double strong(int opp) { double b = 1.0 / (opp + 1); return b + (1 - b) * 0.35; }
    static double value(int opp) { double b = 1.0 / (opp + 1); return b + (1 - b) * 0.12; }

    /** pot·call·stack은 원 단위, 모르면 -1. 팟을 모르면 null */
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

    private static Advice bet(String what, long amt, long stack, String note, int color) {
        if (stack > 0 && amt >= stack * 0.8) return new Advice("올인 " + Parse.won(stack), color);
        return new Advice(what + Parse.won(amt) + note, color);
    }

    private static String pct(double v) { return Math.round(v * 100) + "%"; }
}
