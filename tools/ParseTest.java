package com.mins.holdem;

/** PC 시험: 글자 인식 결과 해석 · 금액 · 베팅 추천 */
public class ParseTest {
    static int bad = 0;
    static void r(String in, char want) {
        char got = Parse.rank(in);
        if (got != want) bad++;
        System.out.printf("숫자 %-8s → %s %s%n", in, got == 0 ? "모름" : String.valueOf(got), got == want ? "OK" : "틀림(기대 " + (want == 0 ? "모름" : want) + ")");
    }
    static void m(String in, long want) {
        long got = Parse.money(in);
        if (got != want) bad++;
        System.out.printf("금액 %-14s → %d %s%n", in, got, got == want ? "OK" : "틀림(기대 " + want + ")");
    }
    static void c(String in, long want) {
        long got = Parse.callAmount(in);
        if (got != want) bad++;
        System.out.printf("버튼 %-22s → %d %s%n", in.replace("\n", "/"), got, got == want ? "OK" : "틀림(기대 " + want + ")");
    }
    static void a(double eq, int opp, long pot, long call, long stack) {
        Advice x = Advice.of(eq, opp, pot, call, stack);
        System.out.printf("승률 %.0f%% 상대%d 팟 %s 콜 %s 칩 %s → %s%n", eq * 100, opp, Parse.won(pot), call > 0 ? Parse.won(call) : "없음", stack > 0 ? Parse.won(stack) : "?", x == null ? "-" : x.text);
    }
    public static void main(String[] x) {
        r("888", '8'); r("8 8 8", '8'); r("B8B", '8'); r("&&8", '8'); r("BBB", '8');
        r("222", '2'); r("Z22", '2'); r("2", '2'); r("ZZZ", '2');
        r("101010", 'T'); r("1O1O1O", 'T'); r("IOIOIO", 'T'); r("10", 'T');
        r("AAA", 'A'); r("JJJ", 'J'); r("QQQ", 'Q'); r("000", 'Q'); r("KKK", 'K'); r("777", '7'); r("555", '5'); r("666", '6');
        r("", (char) 0); r("1", (char) 0); r("8K2", (char) 0);
        m("560만", 5_600_000); m("Pot : 560만", 5_600_000); m("1460만 9600", 14_609_600); m("1억 2000만", 120_000_000); m("20,000", 20_000); m("콜 40만", 400_000); m("체크", -1);
        c("폴드\n체크\n레이즈", 0); c("폴드\n콜 4만\n레이즈", 40_000); c("폴드\n콜\n4만\n레이즈", 40_000); c("4만\n콜", 40_000);
        c("폴드\n올인 498만", 4_980_000); c("콜 1460만 9600\n레이즈", 14_609_600); c("", -1); c("벳", -1);
        System.out.println(Parse.won(14_609_600) + " / " + Parse.won(120_000_000) + " / " + Parse.round2(3_733_333));
        a(0.223, 2, 5_600_000, 0, 2_010_000);
        a(0.80, 1, 5_600_000, 0, 20_000_000);
        a(0.62, 1, 1_000_000, 0, 20_000_000);
        a(0.40, 1, 1_000_000, 0, 20_000_000);
        a(0.30, 1, 1_000_000, 500_000, 20_000_000);
        a(0.40, 1, 1_000_000, 500_000, 20_000_000);
        a(0.80, 1, 1_000_000, 500_000, 20_000_000);
        a(0.80, 1, 1_000_000, 500_000, 900_000);
        a(0.208, 4, 70_000, 0, 4_980_000);
        a(0.33, 4, 70_000, 0, 4_980_000);
        a(0.50, 4, 70_000, 0, 4_980_000);
        a(0.45, 2, 300_000, 0, 4_980_000);
        System.out.println(bad == 0 ? "전부 통과" : "실패 " + bad + "건");
    }
}
