package com.mins.holdem;

/** 기준 글자 모양(대표님 화면 캡처 2026-11-29 두 장에서 뽑음). 처음 보는 숫자는 글자 인식으로 읽고 저장해 늘려 가요. */
final class Seeds {
    private Seeds() {}

    static final String[] RANKS = {
            // 내 카드 글꼴 (캡처 2장)
            "K|714|zzaaizzizzagzzjazzdvzraazzyzwbaazzzzeaaazzzzlaaazzozzeaazzbuzuaazzafyznazzaaizzizzaaaqzx",
            "Q|902|adqwvmaabuzwxznalzlacuzdtuaaadzmznaaaawsznaaaavuwrafynzonyganzzgdyztvzuaaixzzxyfaabgeavt",
            "Q|918|afuzyqcadyzxzzqanyjabszivraaabypzkaaaasuzjaaaasuxoaezoxrryeaqzzkfyxptzxaakzzzzzeaaenjdwu",
            "4|660|aaaalyyaaaaizzzaaacxzzzaabuzszzaaozuazzahzyfazzaxzqggzzgzzzzzzzztttttzztaaaaazzaaaaaaxxa",
            // 공개 카드 글꼴 (자리마다 조금씩 달라 같은 숫자도 여러 개)
            "3|725|aagrzzreaizztxzvanrgagzzaaaadtzraaarzzoaaaanzzxdaaaacrztrtaaakztxzlaizzinzzzzznaantxrgaa",
            "3|718|acqzzzoaaxzvnxzpcrnaaizraaaaivziaaazzznaaaatxzwgaaaaarzwnnaaaizzzzgactzrqzztxzwcaozzzoca",
            "9|641|cnvzztiaqzxnrzznzzdaarzzzzcaapzzvzwltzzogxzzzzvcaaitzzgaaacxzraaaarzwaaaaizziaaaagwoaaaa",
            "T|850|ntadxzlavzaqzzzgnzaxrgznkzazkawtkzgzkatukzgzkarzkzgzkarzkzguqauwkzgpxnztkzgfzzzjdreamzpa",
            "T|805|tfalwrfazjdzzzwaznlzlnzizpnzgazputnzgattutjzgaoupxgzjanzpzazpanznzdtzoxwkzgfxzzqdrcagttc",
    };

    /** 내 카드 글꼴과 거의 같은 Roboto Bold로 그린 13개 숫자(예비 기준, Reader.fontGuess) */
    static final String[] HAND_FONT = {
            "A|930|aabywaaaaaizzeaaaapyzmaaaawsttaaafzmnzcaamzfhzjaatydezraczzzzzxaiztqquzgpzeaahzowxaaabyv",
            "2|687|ajuzzuiajzyqszzgvzkaatzpnndaarzoaaaaeyzfaaacvzoaaabuzraaabuzraaabtzsbaaarzztssssuzzzzzzz",
            "3|681|akuzzujalzyppyzjsxlaapztaaaaapzraafnpzwdaakzzznaaabdeuzoccaaaizyxzkaamzxmzyrszzkakvzzuia",
            "4|719|aaaatzsaaaakzzsaaadxzzsaaaszpzsaajznlzsacxvblzsapzjdnztdzzzzzzzznoootzwoaaaalzsaaaaalzsa",
            "5|670|czzzzzzofzysssskiztaaaaalzqehdaaozyzzzrbisogkyzpaaaaamzwffbaajzzvznaarztjzztuzzgaiuzzuha",
            "6|678|aaepvyfaahyzxseadyzlaaaaozpdheaavzuzzzsbzzwklyzpzzgaalzxyzgaaizzrzoaapzteyztuzygafsyztga",
            "7|702|zzzzzzzzppppptzuaaaaatzjaaaagzwbaaaarzmaaaaezycaaaaqzoaaaadzzeaaaaozraaaacyzgaaaanzuaaaa",
            "8|655|alvzzujalzypqzzjtzpaarzsszpaarzqfyzpqzxebqzzzzpaqztefuzpzziaajzyyzlaanzyozyrszzmalvzzvla",
            "9|661|aiuzztgaizzrszyeuzpaaqzrzziaaizyxzlaajzzqzxjivzzctzzzuzwaaehcqzpaaabmzxdaevyzyhaagyvodaa",
            "T|1405|ajiabuxfrzkakwtqxwkaqlgwcskasidyaskatidzaskatidzaskatidzaskasjdyaskaqmgvaskajxvqaqjabuxe",
            "J|652|aaaaanzzaaaaanzzaaaaanzzaaaaanzzaaaaanzzaaaaanzzaaaaanzzkkeaanzzxznaaszwnzzuwzzialvzztha",
            "Q|716|agtzztgafyxmmxyfrziaaizrxybaabyxzxaaaaxzzyaaaaxzuzdaadzukzsccszlaqzzzzsaaagmnxyiaaaaaduk",
            "K|807|zzaabvzozzaapzuazzahzyeazzcxzjaazzpzraaazzzzuaaazzxwzkaazzhizxcazzaaszoazzaafzzezzaaaqzt",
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
