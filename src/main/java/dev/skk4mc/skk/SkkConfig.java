package dev.skk4mc.skk;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/** 設定値。config/skk/skk4mc.properties に保存する。Minecraftには依存しない。 */
public final class SkkConfig {
    public enum EnterMode { COMMIT_ONLY, COMMIT_AND_PASS }

    public boolean enabled = true;
    public SkkEngine.Mode initialMode = SkkEngine.Mode.ASCII;
    public boolean resetModeOnOpen = false;
    /** Sticky Shift に使うキー（1文字）。空ならオフ。使える文字は {@link #isValidStickyKey}。 */
    public String stickyKey = "";
    public EnterMode enterMode = EnterMode.COMMIT_ONLY;
    /** 句読点（2文字：読点＋句点）。 */
    public String punctuation = "、。";
    /** スペースで1つずつ出す候補の数。これを超えると一覧表示。 */
    public int inlineCount = 4;
    public String selectionKeys = "asdfjkl";
    public boolean signsAndBooks = true;
    public boolean showIndicatorInAscii = false;
    /** 未確定文字列を入力欄の中に直接表示する。 */
    public boolean inlinePreedit = true;

    public static final String[] PUNCT_CHOICES = {"、。", "，．", "，。"};
    public static final String[] SELECTION_CHOICES = {"asdfjkl", "1234567", "aoeuhtn"};

    private transient Path file;

    public static SkkConfig load(Path file) {
        SkkConfig c = new SkkConfig();
        c.file = file;
        if (file == null || !Files.exists(file)) return c;
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) { p.load(r); }
        catch (IOException e) { return c; }
        c.enabled = bool(p, "enabled", c.enabled);
        c.initialMode = parseEnum(SkkEngine.Mode.class, p.getProperty("initialMode"), c.initialMode);
        c.resetModeOnOpen = bool(p, "resetModeOnOpen", c.resetModeOnOpen);
        String sticky = p.getProperty("stickyKey");
        if (sticky != null && (sticky.isEmpty() || sticky.length() == 1 && isValidStickyKey(sticky.charAt(0))))
            c.stickyKey = sticky;
        c.enterMode = parseEnum(EnterMode.class, p.getProperty("enterMode"), c.enterMode);
        c.punctuation = oneOf(p.getProperty("punctuation"), PUNCT_CHOICES, c.punctuation);
        c.inlineCount = intIn(p, "inlineCount", 1, 7, c.inlineCount);
        c.selectionKeys = oneOf(p.getProperty("selectionKeys"), SELECTION_CHOICES, c.selectionKeys);
        c.signsAndBooks = bool(p, "signsAndBooks", c.signsAndBooks);
        c.showIndicatorInAscii = bool(p, "showIndicatorInAscii", c.showIndicatorInAscii);
        c.inlinePreedit = bool(p, "inlinePreedit", c.inlinePreedit);
        return c;
    }

    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("enabled", String.valueOf(enabled));
        p.setProperty("initialMode", initialMode.name());
        p.setProperty("resetModeOnOpen", String.valueOf(resetModeOnOpen));
        p.setProperty("stickyKey", stickyKey);
        p.setProperty("enterMode", enterMode.name());
        p.setProperty("punctuation", punctuation);
        p.setProperty("inlineCount", String.valueOf(inlineCount));
        p.setProperty("selectionKeys", selectionKeys);
        p.setProperty("signsAndBooks", String.valueOf(signsAndBooks));
        p.setProperty("showIndicatorInAscii", String.valueOf(showIndicatorInAscii));
        p.setProperty("inlinePreedit", String.valueOf(inlinePreedit));
        try {
            Files.createDirectories(file.getParent());
            try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) { p.store(w, "SKK4MC settings"); }
        } catch (IOException ignored) {}
    }

    /**
     * Sticky Shift に使える文字か。英字・空白はローマ字入力やSKKの操作と重なるので使えない。
     * 記号・数字なら何でもよい（そのキー自体は2回押しで入力できる）。
     */
    public static boolean isValidStickyKey(char c) {
        return c > ' ' && c <= '~' && !(c >= 'a' && c <= 'z') && !(c >= 'A' && c <= 'Z');
    }

    private static boolean bool(Properties p, String k, boolean def) {
        String v = p.getProperty(k);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static int intIn(Properties p, String k, int min, int max, int def) {
        String v = p.getProperty(k);
        if (v == null) return def;
        try { return Math.max(min, Math.min(max, Integer.parseInt(v.trim()))); }
        catch (NumberFormatException e) { return def; }
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> cls, String v, E def) {
        if (v == null) return def;
        try { return Enum.valueOf(cls, v.trim()); } catch (IllegalArgumentException e) { return def; }
    }

    private static String oneOf(String v, String[] choices, String def) {
        if (v == null) return def;
        for (String c : choices) if (c.equals(v)) return c;
        return def;
    }
}
