package dev.skk4mc.skk;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** ローマ字→ひらがな変換（SKK標準に近いルール）。 */
public final class Romaji {
    private static final Map<String, String> TABLE = new HashMap<>();
    private static final Set<String> PREFIXES = new HashSet<>();

    private static void row(String cons, String kana) {
        String[] k = kana.split(" ");
        String v = "aiueo";
        for (int i = 0; i < 5; i++) if (!k[i].equals("-")) TABLE.put(cons + v.charAt(i), k[i]);
    }

    static {
        row("", "あ い う え お");
        row("k", "か き く け こ");   row("g", "が ぎ ぐ げ ご");
        row("s", "さ し す せ そ");   row("z", "ざ じ ず ぜ ぞ");
        row("t", "た ち つ て と");   row("d", "だ ぢ づ で ど");
        row("n", "な に ぬ ね の");   row("h", "は ひ ふ へ ほ");
        row("b", "ば び ぶ べ ぼ");   row("p", "ぱ ぴ ぷ ぺ ぽ");
        row("m", "ま み む め も");   row("y", "や い ゆ いぇ よ");
        row("r", "ら り る れ ろ");   row("w", "わ うぃ う うぇ を");
        row("f", "ふぁ ふぃ ふ ふぇ ふぉ");
        row("v", "ゔぁ ゔぃ ゔ ゔぇ ゔぉ");
        row("j", "じゃ じ じゅ じぇ じょ");
        row("sh", "しゃ し しゅ しぇ しょ");
        row("ch", "ちゃ ち ちゅ ちぇ ちょ");
        row("ts", "つぁ つぃ つ つぇ つぉ");
        row("th", "てゃ てぃ てゅ てぇ てょ");
        row("dh", "でゃ でぃ でゅ でぇ でょ");
        row("x", "ぁ ぃ ぅ ぇ ぉ");
        row("xy", "ゃ ぃ ゅ ぇ ょ");
        String[][] yoon = {{"ky", "き"}, {"gy", "ぎ"}, {"sy", "し"}, {"zy", "じ"}, {"jy", "じ"},
                {"ty", "ち"}, {"cy", "ち"}, {"dy", "ぢ"}, {"ny", "に"}, {"hy", "ひ"}, {"by", "び"},
                {"py", "ぴ"}, {"my", "み"}, {"ry", "り"}};
        for (String[] y : yoon) {
            String i = y[1];
            row(y[0], i + "ゃ " + i + "ぃ " + i + "ゅ " + i + "ぇ " + i + "ょ");
        }
        String[][] misc = {
                {"nn", "ん"}, {"n'", "ん"}, {"xtu", "っ"}, {"xtsu", "っ"}, {"xwa", "ゎ"},
                {"xka", "ゕ"}, {"xke", "ゖ"},
                {"-", "ー"}, {",", "、"}, {".", "。"}, {"[", "「"}, {"]", "」"},
                {"!", "！"}, {"?", "？"}, {"~", "〜"},
                {"z,", "‥"}, {"z.", "…"}, {"z/", "・"}, {"z-", "〜"},
                {"zh", "←"}, {"zj", "↓"}, {"zk", "↑"}, {"zl", "→"},
                {"z[", "『"}, {"z]", "』"},
        };
        for (String[] m : misc) TABLE.put(m[0], m[1]);
        for (String key : TABLE.keySet())
            for (int i = 1; i < key.length(); i++) PREFIXES.add(key.substring(0, i));
    }

    private final StringBuilder pending = new StringBuilder();

    public String pending() { return pending.toString(); }
    public boolean isEmpty() { return pending.length() == 0; }
    public void clear() { pending.setLength(0); }
    public void backspace() { if (pending.length() > 0) pending.setLength(pending.length() - 1); }

    /** 未確定のローマ字に c を足すと、変換表のどれかの続きになるか（"z" + 'l' → "zl" など）。 */
    public boolean continues(char c) {
        if (pending.length() == 0) return false;
        String s = pending.toString() + c;
        return TABLE.containsKey(s) || PREFIXES.contains(s);
    }

    /** 1文字入力し、確定したかなを返す（なければ空文字）。 */
    public String feed(char c) {
        StringBuilder out = new StringBuilder();
        pending.append(c);
        while (pending.length() > 0) {
            String p = pending.toString();
            if (PREFIXES.contains(p)) break;
            String exact = TABLE.get(p);
            if (exact != null) { out.append(exact); pending.setLength(0); break; }
            if (p.length() == 1) { out.append(p); pending.setLength(0); break; }
            char a = p.charAt(0), b = p.charAt(1);
            if (a == 'n' && !isVowel(b) && b != 'y') { out.append('ん'); pending.deleteCharAt(0); continue; }
            if (a == b && Character.isLetter(a) && !isVowel(a)) { out.append('っ'); pending.deleteCharAt(0); continue; }
            pending.deleteCharAt(0);
        }
        return out.toString();
    }

    /** 未確定のローマ字を確定させる（"n" は「ん」、それ以外は捨てる）。 */
    public String flush() {
        String r = pending.toString().equals("n") ? "ん" : "";
        pending.setLength(0);
        return r;
    }

    private static boolean isVowel(char c) { return "aiueo".indexOf(c) >= 0; }
}
