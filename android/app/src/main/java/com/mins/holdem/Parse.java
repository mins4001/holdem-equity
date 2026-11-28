package com.mins.holdem;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 글자 인식 결과 해석: 카드 숫자 · 게임 금액(억/만). 순수 자바라 PC에서 시험(tools/ParseTest). */
final class Parse {
    private Parse() {}

    /**
     * 카드 숫자 하나를 세 번 붙여 쓴 그림(예: 888, 101010)을 읽은 글자 → 랭크(23456789TJQKA), 모르면 0.
     * 한 글자만 따로 두면 글자 인식이 잘 못 읽어서 같은 숫자를 반복해 낱말처럼 만들어 읽힌다.
     */
    static char rank(String raw) {
        String t = raw.toUpperCase().replace('&', '8').replace('$', 'S').replace('§', '5').replace('|', 'I')
                .replaceAll("[^0-9A-Z]", "");
        if (t.isEmpty()) return 0;
        // 10: 1O·IO·LO·10 이 반복
        if (t.matches("([1IL][0OQD]){1,3}") || t.matches("([1IL][0OQD])+[1IL]?")) return 'T';
        Map<Character, Integer> cnt = new HashMap<>();
        char best = 0;
        int bn = 0;
        for (int i = 0; i < t.length(); i++) {
            char c = one(t.charAt(i));
            if (c == 0) continue;
            int n = cnt.merge(c, 1, Integer::sum);
            if (n > bn) { bn = n; best = c; }
        }
        // 한 글자면 그대로, 여러 글자면 절반 이상이 같아야 인정
        if (best == 0) return 0;
        if (t.length() == 1 || bn * 2 >= t.length()) return best;
        return 0;
    }

    private static char one(char c) {
        switch (c) {
            case 'O': case '0': case 'D': return 'Q';
            case 'B': return '8';
            case 'S': return '5';
            case 'G': return '6';
            case 'Z': case 'R': return '2';
            case 'T': case 'Y': return '7';
            case 'I': case 'L': case '1': return 0;
        }
        return "A23456789JQK".indexOf(c) >= 0 ? c : 0;
    }

    private static final Pattern MONEY = Pattern.compile("(\\d[\\d,]*)\\s*(억|만)?");

    /** "1460만 9600" → 14609600, "1억 2000만" → 120000000, 숫자 없으면 -1 */
    static long money(String s) {
        if (s == null) return -1;
        Matcher m = MONEY.matcher(s.replace('O', '0').replace('o', '0'));
        long v = 0;
        boolean any = false;
        while (m.find()) {
            String d = m.group(1).replace(",", "");
            if (d.isEmpty() || d.length() > 12) continue;
            long n = Long.parseLong(d);
            String u = m.group(2);
            v += "억".equals(u) ? n * 100_000_000L : "만".equals(u) ? n * 10_000L : n;
            any = true;
        }
        return any ? v : -1;
    }

    /**
     * 가운데 버튼 글자 → 받을 베팅(콜 금액). 「체크」면 0, 「콜 4만」「콜\n4만」「4만\n콜」이면 그 금액, 모르면 -1.
     * 글자 인식이 「콜」과 금액을 두 줄로 나눠 읽는 경우가 있어 줄을 합쳐서 본다.
     */
    static long callAmount(String btn) {
        if (btn == null) return -1;
        String t = btn.replace('\n', ' ');
        int c = t.indexOf("콜");
        if (c < 0) c = t.indexOf("올인");
        if (c >= 0) {
            long after = money(cutAtWord(t.substring(c + 1)));
            if (after > 0) return after;
            long before = money(t.substring(0, c));
            if (before > 0) return before;
        }
        if (t.contains("체크")) return 0;
        return -1;
    }

    private static String cutAtWord(String s) {
        int end = s.length();
        for (String w : new String[]{"레이즈", "폴드", "체크", "벳", "올인"}) { int i = s.indexOf(w); if (i >= 0) end = Math.min(end, i); }
        return s.substring(0, end);
    }

    /** 14609600 → "1460만", 120000000 → "1억 2000만" */
    static String won(long v) {
        if (v >= 100_000_000L) {
            long e = v / 100_000_000L, m = (v % 100_000_000L) / 10_000L;
            return m == 0 ? e + "억" : e + "억 " + m + "만";
        }
        if (v >= 10_000L) return (v / 10_000L) + "만";
        return String.valueOf(v);
    }

    /** 유효숫자 두 자리로 반올림 (예: 3733333 → 3700000) */
    static long round2(long v) {
        if (v < 100) return v;
        long p = 1;
        while (v / p >= 100) p *= 10;
        return Math.round(v / (double) p) * p;
    }
}
