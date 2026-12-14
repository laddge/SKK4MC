package dev.skk4mc;

import net.minecraft.client.gui.screens.Screen;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * 看板・本のカーソルが実際に描かれた画面座標。Mixin が描画中に記録し、
 * 同じフレームの後半で SkkOverlay が読む。毎フレーム最初に消す。
 */
public final class CaretHint {
    private static WeakReference<Screen> screen = new WeakReference<>(null);
    static float x, top, bottom;

    private CaretHint() {}

    public static void set(Screen s, float cx, float cTop, float cBottom) {
        screen = new WeakReference<>(s);
        x = cx; top = cTop; bottom = cBottom;
    }

    static void clear() { screen = new WeakReference<>(null); }

    static boolean has(Screen s) { return s != null && screen.get() == s; }

    /** 本の Pos2i（private クラス）から x, y を読む。int フィールドを宣言順に x, y とみなす。 */
    public static int[] readPos(Object pos) {
        int[] out = new int[2];
        int i = 0;
        try {
            for (Field f : pos.getClass().getDeclaredFields()) {
                if (f.getType() != int.class || Modifier.isStatic(f.getModifiers())) continue;
                f.setAccessible(true);
                out[i++] = f.getInt(pos);
                if (i == 2) break;
            }
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return i == 2 ? out : null;
    }
}
