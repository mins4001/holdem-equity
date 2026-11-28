package com.mins.holdem;

/** 기준 글자 모양(대표님 화면 캡처 2026-11-29에서 뽑음). 처음 보는 숫자는 글자 인식으로 읽고 저장해 늘려 가요. */
final class Seeds {
    private Seeds() {}

    static final String[] RANKS = {
            // 내 카드 글꼴
            "K|714|zzaaizzizzagzzjazzdvzraazzyzwbaazzzzeaaazzzzlaaazzozzeaazzbuzuaazzafyznazzaaizzizzaaaqzx",
            "Q|902|adqwvmaabuzwxznalzlacuzdtuaaadzmznaaaawsznaaaavuwrafynzonyganzzgdyztvzuaaixzzxyfaabgeavt",
            // 공개 카드 글꼴
            "3|725|aagrzzreaizztxzvanrgagzzaaaadtzraaarzzoaaaanzzxdaaaacrztrtaaakztxzlaizzinzzzzznaantxrgaa",
            "9|641|cnvzztiaqzxnrzznzzdaarzzzzcaapzzvzwltzzogxzzzzvcaaitzzgaaacxzraaaarzwaaaaizziaaaagwoaaaa",
            "T|850|ntadxzlavzaqzzzgnzaxrgznkzazkawtkzgzkatukzgzkarzkzgzkarzkzguqauwkzgpxnztkzgfzzzjdreamzpa",
    };

    static final String[] SUITS = {
            "h|1103|drujbpunbuzzzwzzzqzzzzzzzzuxzzzzzzzslzzzzzzyfaszzzzziaabtzzzkaaaadxzqaaaaaagtbaaa",
            "s|977|aaagsbaaaaaexzvcaaagyzzztbadyzzzzztbuzzzzzzzozzzzzzzzxvzzzxzzzoesuniquobaaaoyiaaa",
            "c|1118|aaagxzjaaaaaxzzzaaaaazzzwaaaglxzzolckzzzzzzzttzzzzzzzzxzzzuzzzuiutjjrtqdaacvxeaaa",
            "s|1059|aaactjaaaaacuzzjaaacuzzzzjafuzzzzzzivzzzzzzzxzzzzzzzzzxzzzuzzztdqrjlntncaacvziaaa",
            "h|1233|etwoaoxtfszzzxzzzxzzzzzzzzzxzzzzzzzxkzzzzzzzkatzzzzznaacwzzzqaaaacxztaaaaaagxcaaa",
            "d|941|aaaqpcaaaactzzucaaarzzzzxfaqzzzzzzxgzzzzzzzzzgxzzzzzziafxzzzznaaacuzzpaaaaacttaaa",
    };
}
