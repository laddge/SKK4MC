package dev.skk4mc.skk;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * SKK入力エンジン本体。Minecraftには依存しない。
 * 文字入力は onChar、特殊キー（Enter/BS/Ctrl+J/Ctrl+G）は onKey に渡す。
 * 確定文字列は sink に流れる。
 */
public final class SkkEngine {
    public enum Mode {
        ASCII("SKK", "英字"), HIRAGANA("かな", "かな"), KATAKANA("カナ", "カナ"),
        HANKAKU("半ｶﾅ", "半角カナ"), ZENKAKU("全英", "全角英数");

        /** 入力欄の上に出す短い表示。 */
        public final String label;
        /** 設定画面での名前。 */
        public final String displayName;

        Mode(String label, String displayName) { this.label = label; this.displayName = displayName; }

        /** ローマ字かな変換をするモードか。 */
        public boolean isKana() { return this == HIRAGANA || this == KATAKANA || this == HANKAKU; }
    }
    private enum State { NONE, PREEDIT, OKURI, CONVERT, REGISTER }

    // GLFWのキーコード（Minecraft非依存にするため数値で持つ）
    public static final int KEY_ENTER = 257, KEY_KP_ENTER = 335, KEY_BACKSPACE = 259,
            KEY_J = 74, KEY_G = 71, KEY_Q = 81, MOD_CTRL = 2;
    private static final int MAX_DEPTH = 3;

    private final Consumer<String> sink;
    private final SkkDictionary dict;
    private final int depth;
    private final SkkConfig cfg;
    private boolean sticky; // Sticky Shift が押された直後

    private Mode mode = Mode.ASCII;
    private State state = State.NONE;
    private boolean abbrev;
    private final Romaji romaji = new Romaji();
    private final StringBuilder kana = new StringBuilder();   // 見出し（ひらがな／abbrevなら英字）
    private final StringBuilder okuri = new StringBuilder();  // 送り仮名
    private char okuriTyped;
    private String key = "";
    private List<String> cands = new ArrayList<>();
    private int index;
    private SkkEngine child;
    private final StringBuilder regWord = new StringBuilder();

    public SkkEngine(Consumer<String> sink, SkkDictionary dict, SkkConfig cfg) { this(sink, dict, cfg, 0); }
    private SkkEngine(Consumer<String> sink, SkkDictionary dict, SkkConfig cfg, int depth) {
        this.sink = sink; this.dict = dict; this.cfg = cfg; this.depth = depth;
        this.mode = cfg.initialMode;
    }

    private int inline() { return Math.max(1, cfg.inlineCount); }
    private String labels() { return cfg.selectionKeys; }

    /** ローマ字を1文字送り、句読点を設定に合わせて置き換える。 */
    private String feed(char c) {
        String s = romaji.feed(c);
        if (s.isEmpty()) return s;
        String pu = cfg.punctuation;
        return s.replace('、', pu.charAt(0)).replace('。', pu.charAt(1));
    }

    public Mode mode() { return mode; }
    public void setMode(Mode m) { mode = m; }

    /** 変換中や未確定ローマ字があるか。 */
    public boolean isBusy() { return state != State.NONE || !romaji.isEmpty() || sticky; }

    /** 入力中の内容を捨てる（モードは維持）。 */
    public void resetComposition() {
        state = State.NONE; abbrev = false; romaji.clear(); sticky = false;
        kana.setLength(0); okuri.setLength(0); cands = new ArrayList<>(); index = 0;
        child = null; regWord.setLength(0);
    }

    // ───────────── 文字入力 ─────────────

    public boolean onChar(char c) {
        if (state == State.REGISTER) { if (!child.onChar(c)) regWord.append(c); return true; }
        // Sticky Shift：指定キーの次の1文字を大文字として扱う。2回押すとそのキー自体を入力。
        if (!cfg.stickyKey.isEmpty() && kanaInput()) {
            if (sticky) {
                sticky = false;
                if (c != cfg.stickyKey.charAt(0)) c = Character.toUpperCase(c);
            } else if (c == cfg.stickyKey.charAt(0)) {
                sticky = true;
                return true;
            }
        }
        return switch (state) {
            case CONVERT -> convertChar(c);
            case PREEDIT, OKURI -> preeditChar(c);
            default -> noneChar(c);
        };
    }

    private boolean noneChar(char c) {
        if (mode == Mode.ASCII) return false;
        if (mode == Mode.ZENKAKU) { sink.accept(String.valueOf(KanaUtil.toZenkaku(c))); return true; }
        // ローマ字の途中なら、l・q などのコマンドより変換を優先する（zl → → など）
        if (romaji.continues(c)) { emitKana(feed(c)); return true; }
        switch (c) {
            case 'l' -> { flushToSink(); mode = Mode.ASCII; return true; }
            case 'L' -> { flushToSink(); mode = Mode.ZENKAKU; return true; }
            case 'q' -> { flushToSink(); mode = mode == Mode.HIRAGANA ? Mode.KATAKANA : Mode.HIRAGANA; return true; }
            case 'Q' -> { flushToSink(); startPreedit(); return true; }
            case '/' -> { if (romaji.isEmpty()) { startPreedit(); abbrev = true; return true; } }
            default -> {}
        }
        if (c >= 'A' && c <= 'Z') {
            flushToSink();
            startPreedit();
            kana.append(feed(Character.toLowerCase(c)));
            return true;
        }
        emitKana(feed(c));
        return true;
    }

    private boolean preeditChar(char c) {
        if (abbrev) {
            if (c == ' ') convertOrCancel();
            else kana.append(c);
            return true;
        }
        if (state == State.OKURI) { feedOkuri(Character.toLowerCase(c)); return true; }
        if (c == ' ') {
            kana.append(romaji.flush());
            convertOrCancel();
            return true;
        }
        if (c == 'q') { // ▽中の q：カタカナ（カナ・半角カナモードならひらがな）で確定
            kana.append(romaji.flush());
            String s = kana.toString();
            resetComposition();
            sink.accept(mode == Mode.HIRAGANA ? KanaUtil.toKatakana(s) : s);
            return true;
        }
        if (c == 'l' && romaji.isEmpty()) { commitAll(); mode = Mode.ASCII; return true; }
        if (c >= 'A' && c <= 'Z' && kana.length() > 0) { // 送り仮名の開始
            kana.append(romaji.flush());
            state = State.OKURI;
            okuri.setLength(0);
            okuriTyped = Character.toLowerCase(c);
            feedOkuri(okuriTyped);
            return true;
        }
        kana.append(feed(Character.toLowerCase(c)));
        return true;
    }

    private void feedOkuri(char c) {
        okuri.append(feed(c));
        if (romaji.isEmpty() && okuri.length() > 0) {
            char k = KanaUtil.okuriKey(okuri.charAt(0), okuriTyped);
            startConvert(kana.toString() + k);
        }
    }

    private boolean convertChar(char c) {
        if (index >= inline()) { // 一覧表示中
            int i = labels().indexOf(c);
            if (i >= 0 && index + i < cands.size()) { index += i; commitCandidate(); }
            else if (c == ' ') next();
            else if (c == 'x') prev();
            return true;
        }
        if (c == ' ') { next(); return true; }
        if (c == 'x') { prev(); return true; }
        commitCandidate();      // 他の文字を打つと暗黙に確定して続行
        return onChar(c);
    }

    // ───────────── 特殊キー ─────────────

    public boolean onKey(int keyCode, int mods) {
        boolean ctrl = (mods & MOD_CTRL) != 0;
        boolean enter = keyCode == KEY_ENTER || keyCode == KEY_KP_ENTER;

        if (state == State.REGISTER) {
            if (child.isBusy()) { child.onKey(keyCode, mods); return true; }
            if (enter) {
                String w = regWord.toString();
                if (w.isEmpty()) backToPreedit();
                else commitWord(w);
                return true;
            }
            if (ctrl && keyCode == KEY_G) { backToPreedit(); return true; }
            if (keyCode == KEY_BACKSPACE) { if (regWord.length() > 0) regWord.setLength(regWord.length() - 1); return true; }
            child.onKey(keyCode, mods);
            return true;
        }

        // Ctrl+Q：かなモードでは半角カナモード切替、▽中は半角カナ（abbrevなら全角英数）で確定
        if (ctrl && keyCode == KEY_Q) {
            if (state == State.NONE) {
                if (!mode.isKana()) return false;
                flushToSink();
                mode = mode == Mode.HANKAKU ? Mode.HIRAGANA : Mode.HANKAKU;
            } else if (state == State.PREEDIT || state == State.OKURI) {
                String s = kana.toString() + okuri + romaji.flush();
                boolean ab = abbrev;
                resetComposition();
                sink.accept(ab ? KanaUtil.toZenkaku(s) : KanaUtil.toHankaku(s));
            }
            return true;
        }

        if (ctrl && keyCode == KEY_J) {
            if (state == State.NONE) {
                flushToSink();
                if (!mode.isKana()) mode = Mode.HIRAGANA;
            } else commitAll();
            return true;
        }

        if (state == State.NONE) {
            if (sticky && (keyCode == KEY_BACKSPACE || (ctrl && keyCode == KEY_G))) { sticky = false; return true; }
            if (romaji.isEmpty()) return false;
            if (keyCode == KEY_BACKSPACE) { romaji.backspace(); return true; }
            if (ctrl && keyCode == KEY_G) { romaji.clear(); return true; }
            if (enter) flushToSink();
            return false;
        }

        // ▽ / ▼ 中
        if (enter) { commitAll(); return cfg.enterMode == SkkConfig.EnterMode.COMMIT_ONLY; }
        if (ctrl && keyCode == KEY_G) {
            if (state == State.CONVERT) backToPreedit(); else resetComposition();
            return true;
        }
        if (keyCode == KEY_BACKSPACE && sticky) { sticky = false; return true; }
        if (keyCode == KEY_BACKSPACE) {
            if (state == State.CONVERT) { backToPreedit(); return true; }
            if (state == State.OKURI) { backToPreedit(); return true; }
            if (!romaji.isEmpty()) romaji.backspace();
            else if (kana.length() > 0) kana.setLength(kana.length() - 1);
            else resetComposition();
            return true;
        }
        return true; // 変換中は他のキー（矢印など）を飲み込む
    }

    // ───────────── 内部処理 ─────────────

    private void startPreedit() {
        state = State.PREEDIT; abbrev = false; romaji.clear();
        kana.setLength(0); okuri.setLength(0);
    }

    /** 見出しが空なら取り消し、あれば変換を始める。 */
    private void convertOrCancel() {
        if (kana.length() == 0) resetComposition(); else startConvert(kana.toString());
    }

    private void startConvert(String k) {
        key = k;
        cands = dict.lookup(k);
        index = 0;
        if (cands.isEmpty()) startRegister(); else state = State.CONVERT;
    }

    private void next() {
        int nxt = index < inline() ? index + 1 : index + labels().length();
        if (nxt >= cands.size()) startRegister(); else index = nxt;
    }

    private void prev() {
        if (index == 0) { backToPreedit(); return; }
        index = index <= inline() ? index - 1 : index - labels().length();
    }

    private void startRegister() {
        if (depth >= MAX_DEPTH) { backToPreedit(); return; }
        state = State.REGISTER;
        regWord.setLength(0);
        child = new SkkEngine(regWord::append, dict, cfg, depth + 1);
        child.mode = Mode.HIRAGANA;
    }

    private void backToPreedit() {
        kana.append(okuri);
        okuri.setLength(0);
        romaji.clear();
        child = null;
        state = State.PREEDIT;
    }

    private void commitCandidate() { commitWord(cands.get(index)); }

    /** 単語に送り仮名を付けて確定し、個人辞書で学習する。 */
    private void commitWord(String w) {
        dict.learn(key, w);
        String out = w + disp(okuri.toString());
        resetComposition();
        sink.accept(out);
    }

    private void commitAll() {
        switch (state) {
            case CONVERT -> commitCandidate();
            case PREEDIT, OKURI -> {
                String s = disp(kana.toString() + okuri + romaji.flush());
                resetComposition();
                sink.accept(s);
            }
            default -> flushToSink();
        }
    }

    /** かな入力として扱う状態か（英字・全英モードで何も入力していない時は違う）。 */
    private boolean kanaInput() {
        return state != State.NONE || mode.isKana();
    }

    private void flushToSink() { emitKana(romaji.flush()); }

    private void emitKana(String s) { if (!s.isEmpty()) sink.accept(disp(s)); }

    private String disp(String s) {
        if (abbrev) return s;
        if (mode == Mode.KATAKANA) return KanaUtil.toKatakana(s);
        if (mode == Mode.HANKAKU) return KanaUtil.toHankaku(s);
        return s;
    }

    // ───────────── 表示用 ─────────────

    public String modeLabel() {
        if (state == State.REGISTER) return child.modeLabel();
        return abbrev ? "aA" : mode.label;
    }

    /** カーソル位置に出す未確定文字列。 */
    public String preedit() {
        String p = preeditBody();
        if (!sticky) return p;
        return state == State.NONE ? p + "▽" : p + "*";
    }

    private String preeditBody() {
        return switch (state) {
            case PREEDIT -> "▽" + disp(kana.toString()) + romaji.pending();
            case OKURI -> "▽" + disp(kana.toString()) + "*" + disp(okuri.toString()) + romaji.pending();
            case CONVERT -> index >= inline()
                    ? "▼" + disp(kana.toString()) + disp(okuri.toString())
                    : "▼" + cands.get(index) + disp(okuri.toString());
            case REGISTER -> "▼" + disp(kana.toString()) + (okuri.length() > 0 ? "*" + disp(okuri.toString()) : "");
            default -> romaji.pending();
        };
    }

    /** 辞書登録中なら「[辞書登録] よみ 入力中…」の行。 */
    public String registerLine() {
        if (state != State.REGISTER) return null;
        String head = "[辞書登録] " + key + "  " + regWord + child.preedit();
        String sub = child.registerLine();
        return sub == null ? head : head + "   " + sub;
    }

    /** 候補一覧（5つ目以降の選択時）。 */
    public String candidateLine() {
        if (state == State.REGISTER) return child.candidateLine();
        if (state != State.CONVERT || index < inline()) return null;
        StringBuilder b = new StringBuilder();
        int end = Math.min(cands.size(), index + labels().length());
        for (int i = index; i < end; i++) b.append(labels().charAt(i - index)).append(':').append(cands.get(i)).append("  ");
        b.append("[残り ").append(cands.size() - end).append(']');
        return b.toString();
    }
}
