package dev.skk4mc;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.util.List;

/**
 * 画面のキー入力を、画面本体より先に横取りしてSKKエンジンへ渡す。
 * 対象：EditBox を使う入力欄（チャット、金床、コマンドブロック、検索欄など）、
 * 看板（吊り看板含む）、本と羽根ペン（本文・署名時のタイトル）。
 */
@Mod.EventBusSubscriber(modid = Skk4mcMod.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ClientEvents {
    private ClientEvents() {}

    /** SKKの入力先を返す。EditBox か、看板・本の画面そのもの。無ければ null。 */
    static Object target(Screen screen) {
        if (!Skk4mcClient.CONFIG.enabled || screen instanceof SkkConfigScreen) return null;
        if (screen instanceof AbstractSignEditScreen || screen instanceof BookEditScreen)
            return Skk4mcClient.CONFIG.signsAndBooks ? screen : null;
        GuiEventListener f = screen.getFocused();
        while (f instanceof ContainerEventHandler c && !(f instanceof EditBox)) f = c.getFocused();
        if (f instanceof EditBox b && b.canConsumeInput()) return b;
        // クリエイティブの検索欄のように、画面のフォーカスとは別に
        // 入力欄自身が入力を受け付ける状態になっている画面がある
        EditBox b = findActiveBox(screen.children(), 0);
        if (b != null) return b;
        return findActiveBoxField(screen);
    }

    private static EditBox findActiveBox(List<? extends GuiEventListener> list, int depth) {
        for (GuiEventListener l : list) {
            if (l instanceof EditBox b && b.canConsumeInput()) return b;
            if (depth < 4 && l instanceof ContainerEventHandler c) {
                EditBox r = findActiveBox(c.children(), depth + 1);
                if (r != null) return r;
            }
        }
        return null;
    }

    /** children に登録されていない入力欄用：画面クラスの EditBox 型フィールドを調べる。 */
    private static EditBox findActiveBoxField(Screen screen) {
        for (Field f : Reflect.instanceFields(screen.getClass(), EditBox.class)) {
            if (Reflect.get(f, screen) instanceof EditBox b && b.canConsumeInput()) return b;
        }
        return null;
    }

    /**
     * クリエイティブで T（チャットキー）を押して検索タブを開いたとき、
     * バニラはその直後の文字入力（"t"）を捨てる。SKKが先に拾うとずれるので、その1文字は素通しする。
     */
    private static boolean skipNextChar;

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onKey(ScreenEvent.KeyPressed.Pre e) {
        Object target = target(e.getScreen());
        if (target == null) {
            if (e.getScreen() instanceof CreativeModeInventoryScreen
                    && Minecraft.getInstance().options.keyChat.matches(e.getKeyCode(), e.getScanCode()))
                skipNextChar = true;
            return;
        }
        skipNextChar = false;
        // 変換中の Esc は画面を閉じずに入力の取り消しにする
        if (e.getKeyCode() == GLFW.GLFW_KEY_ESCAPE) {
            if (Skk4mcClient.owner() == target && Skk4mcClient.ENGINE.isBusy()) {
                Skk4mcClient.cancel(target);
                e.setCanceled(true);
            }
            return;
        }
        if (Skk4mcClient.handleKey(target, e.getKeyCode(), e.getModifiers())) e.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onChar(ScreenEvent.CharacterTyped.Pre e) {
        if (skipNextChar) { skipNextChar = false; return; }
        Object target = target(e.getScreen());
        if (target == null) return;
        if (Skk4mcClient.handleChar(target, e.getCodePoint())) e.setCanceled(true);
    }

    /** 画面を開いたとき：設定によっては初期モードに戻す。 */
    @SubscribeEvent
    public static void onOpen(ScreenEvent.Opening e) {
        // 開いた直後はまだ入力欄が初期化されていないので、画面が開いた時点でまとめて戻す
        Screen s = e.getNewScreen();
        if (Skk4mcClient.CONFIG.resetModeOnOpen && s != null && !(s instanceof SkkConfigScreen)) {
            Skk4mcClient.ENGINE.resetComposition();
            Skk4mcClient.ENGINE.setMode(Skk4mcClient.CONFIG.initialMode);
        }
    }

    /** 設定画面を開くキー（ゲーム中、画面を開いていないとき）。 */
    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (Skk4mcClient.OPEN_CONFIG.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new SkkConfigScreen(null));
        }
    }

    @SubscribeEvent
    public static void onRenderPre(ScreenEvent.Render.Pre e) {
        CaretHint.clear();
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Post e) {
        Object target = target(e.getScreen());
        if (target != null) SkkOverlay.render(e.getGuiGraphics(), e.getScreen(), target);
    }
}
