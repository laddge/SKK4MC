package dev.skk4mc.skk;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;

/** かな・全角変換などの小物。Minecraftには依存しない。 */
public final class KanaUtil {
    private KanaUtil() {}

    public static String toKatakana(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 'ぁ' && c <= 'ゖ') b.append((char) (c + 0x60));
            else if (c == 'ゝ') b.append('ヽ');
            else if (c == 'ゞ') b.append('ヾ');
            else b.append(c);
        }
        return b.toString();
    }

    private static final String FULL = "アイウエオカキクケコサシスセソタチツテトナニヌネノハヒフヘホマミムメモヤユヨラリルレロワヲンァィゥェォャュョッー。「」、・";
    private static final String HALF = "ｱｲｳｴｵｶｷｸｹｺｻｼｽｾｿﾀﾁﾂﾃﾄﾅﾆﾇﾈﾉﾊﾋﾌﾍﾎﾏﾐﾑﾒﾓﾔﾕﾖﾗﾘﾙﾚﾛﾜｦﾝｧｨｩｪｫｬｭｮｯｰ｡｢｣､･";

    /** ひらがな・カタカナを半角カナに（濁点・半濁点は ﾞ ﾟ に分ける）。 */
    public static String toHankaku(String s) {
        String d = Normalizer.normalize(toKatakana(s), Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(d.length());
        for (int i = 0; i < d.length(); i++) {
            char c = d.charAt(i);
            int k = FULL.indexOf(c);
            if (k >= 0) b.append(HALF.charAt(k));
            else if (c == '\u3099') b.append('ﾞ');
            else if (c == '\u309A') b.append('ﾟ');
            else b.append(c);
        }
        return Normalizer.normalize(b.toString(), Normalizer.Form.NFC);
    }

    /** 英数記号を全角に。 */
    public static String toZenkaku(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) b.append(toZenkaku(s.charAt(i)));
        return b.toString();
    }

    public static char toZenkaku(char c) {
        if (c == ' ') return '　';
        if (c >= 0x21 && c <= 0x7E) return (char) (c + 0xFEE0);
        return c;
    }

    private static final Map<Character, Character> OKURI = new HashMap<>();
    static {
        put("あいうえお", "aiueo");
        put("かきくけこ", "kkkkk"); put("がぎぐげご", "ggggg");
        put("さしすせそ", "sssss"); put("ざじずぜぞ", "zzzzz");
        put("たちつてと", "ttttt"); put("だぢづでど", "ddddd");
        put("なにぬねの", "nnnnn"); put("はひふへほ", "hhhhh");
        put("ばびぶべぼ", "bbbbb"); put("ぱぴぷぺぽ", "ppppp");
        put("まみむめも", "mmmmm"); put("やゆよ", "yyy");
        put("らりるれろ", "rrrrr"); put("わを", "ww");
        put("っん", "tn");
    }
    private static void put(String kana, String keys) {
        for (int i = 0; i < kana.length(); i++) OKURI.put(kana.charAt(i), keys.charAt(i));
    }

    /** 送り仮名の先頭文字から、SKK辞書の送りありキーに付けるローマ字1文字を得る。 */
    public static char okuriKey(char kana, char fallback) {
        Character c = OKURI.get(kana);
        return c != null ? c : fallback;
    }
}
