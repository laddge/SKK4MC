package dev.skk4mc;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import dev.skk4mc.skk.SkkConfig;
import dev.skk4mc.skk.SkkDictionary;
import dev.skk4mc.skk.SkkEngine;
import dev.skk4mc.mixin.CreativeModeInventoryScreenAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLPaths;
import org.slf4j.Logger;

import java.io.IOException;
import java.lang.ref.WeakReference;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** クライアント側の共有状態。入力モードは全入力欄で共通。 */
public final class Skk4mcClient {
    private static final Logger LOG = LogUtils.getLogger();
    public static SkkConfig CONFIG;
    public static SkkDictionary DICT;
    public static SkkEngine ENGINE;
    /** 設定画面を開くキー（初期状態は未割り当て。操作設定の「SKK4MC」で割り当て）。 */
    public static final KeyMapping OPEN_CONFIG = new KeyMapping(
            "key.skk4mc.open_config", InputConstants.UNKNOWN.getValue(), "key.categories.skk4mc");

    /** 入力先：EditBox、または看板・本の編集画面そのもの。 */
    private static WeakReference<Object> owner = new WeakReference<>(null);
    private static InputTarget target;
    /** 入力欄に書き込んである未確定文字列とその開始位置。 */
    private static int inlineStart = -1;
    private static String inlineText = "";
    /** 最後に反映した未確定文字列の全体（入りきらなかった分も含む）。 */
    private static String inlineWanted = "";

    private Skk4mcClient() {}

    static void init() {
        Path dir = FMLPaths.CONFIGDIR.get().resolve("skk");
        Path dictDir = dir.resolve("dict");
        try { Files.createDirectories(dictDir); } catch (IOException e) { LOG.warn("[SKK] {}", e.toString()); }

        CONFIG = SkkConfig.load(dir.resolve("skk4mc.properties"));
        DICT = new SkkDictionary(dir.resolve("user-jisyo.utf8"), msg -> LOG.info("[SKK] {}", msg));
        ENGINE = new SkkEngine(Skk4mcClient::commit, DICT, CONFIG);

        // Modリストの「設定」ボタン
        ModLoadingContext.get().registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new ConfigScreenHandler.ConfigScreenFactory((mc, parent) -> new SkkConfigScreen(parent)));
        FMLJavaModLoadingContext.get().getModEventBus()
                .addListener((RegisterKeyMappingsEvent e) -> e.register(OPEN_CONFIG));

        Thread t = new Thread(() -> DICT.loadAll(
                Skk4mcClient.class.getResourceAsStream("/assets/skk4mc/dict/SKK-JISYO.mini.utf8"), dictDir),
                "SKK dictionary loader");
        t.setDaemon(true);
        t.start();
    }

    // ───────── 入力の受け渡し ─────────

    static boolean handleKey(Object o, int keyCode, int mods) {
        return withTarget(o, () -> ENGINE.onKey(keyCode, mods));
    }

    static boolean handleChar(Object o, char c) {
        return withTarget(o, () -> ENGINE.onChar(c));
    }

    static void cancel(Object o) {
        withTarget(o, () -> { ENGINE.resetComposition(); return true; });
    }

    /** 入力先を o にしてエンジンを動かし、結果を入力欄の表示に反映する。 */
    private static boolean withTarget(Object o, BooleanSupplier action) {
        attach(o);
        boolean handled = action.getAsBoolean();
        syncInline();
        return handled;
    }

    // ───────── クリエイティブ検索 ─────────

    /**
     * 確定でクリエイティブのアイテム検索をやり直す。
     * バニラはキー入力の前後で中身を比べて検索するので、直接書き込むと検索されないため。
     */
    private static void refreshCreativeSearch() {
        Screen screen = Minecraft.getInstance().screen;
        // Mixin が当たっていなければ何もしない（落ちないように）
        if (screen instanceof CreativeModeInventoryScreen
                && screen instanceof CreativeModeInventoryScreenAccessor acc
                && owner.get() instanceof EditBox) {
            acc.skk4mc$refreshSearchResults();
        }
    }

    /** 入力先が変わったら、前の入力欄の未確定文字列を消してから切り替える。 */
    private static void attach(Object o) {
        if (owner.get() != o) {
            removeInline();
            ENGINE.resetComposition();
            owner = new WeakReference<>(o);
            target = InputTarget.of(o);
        }
    }

    static Object owner() { return owner.get(); }

    /** 未確定文字列を入力欄の中に書いているか。 */
    static boolean inlineActive(Object o) {
        return CONFIG.inlinePreedit && owner.get() == o && target != null && target.supportsInline();
    }

    private static void commit(String s) {
        removeInline();
        if (target != null) target.commit(s);
        refreshCreativeSearch();
    }

    /** エンジンの未確定文字列を入力欄の中に反映する。 */
    private static void syncInline() {
        String p = inlineActive(owner.get()) ? ENGINE.preedit() : "";
        if (p.equals(inlineWanted)) return;
        removeInline();
        inlineWanted = p;
        if (p.isEmpty() || target == null) return;
        int c = target.cursor();
        int n = target.replace(c, c, p);
        inlineStart = c;
        inlineText = p.substring(0, Math.min(n, p.length()));
    }

    private static void removeInline() {
        if (!inlineText.isEmpty() && target != null) {
            // マウスなどで中身が変わっていたら、別の文字を消さないよう何もしない
            String now = target.textAt(inlineStart, inlineText.length());
            if (now == null || now.equals(inlineText))
                target.replace(inlineStart, inlineStart + inlineText.length(), "");
        }
        inlineText = "";
        inlineWanted = "";
        inlineStart = -1;
    }

    /** 未確定文字列が入力欄に入りきらず、一部しか表示できていないか。 */
    static boolean inlineTruncated() {
        return inlineText.length() < inlineWanted.length();
    }
}
