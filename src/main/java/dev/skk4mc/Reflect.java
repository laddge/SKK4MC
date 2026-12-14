package dev.skk4mc;

import com.mojang.logging.LogUtils;
import net.minecraft.client.gui.screens.Screen;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 画面クラスの private フィールドを型で探す（難読化名に依存しない）。描画スレッドからだけ使う。 */
final class Reflect {
    private static final Logger LOG = LogUtils.getLogger();
    private static final Map<List<Class<?>>, List<Field>> CACHE = new HashMap<>();

    private Reflect() {}

    /** screenClass から Screen の手前までの、type 型のインスタンスフィールド（宣言順、子クラスが先）。 */
    static List<Field> instanceFields(Class<?> screenClass, Class<?> type) {
        return CACHE.computeIfAbsent(List.of(screenClass, type), k -> {
            List<Field> out = new ArrayList<>();
            for (Class<?> c = screenClass; c != null && c != Screen.class; c = c.getSuperclass()) {
                for (Field f : c.getDeclaredFields()) {
                    if (!type.isAssignableFrom(f.getType()) || Modifier.isStatic(f.getModifiers())) continue;
                    try { f.setAccessible(true); out.add(f); }
                    catch (RuntimeException e) { LOG.warn("[SKK] {}", e.toString()); }
                }
            }
            return out;
        });
    }

    /** フィールドの値。読めなければ null。 */
    static Object get(Field f, Object owner) {
        try { return f.get(owner); } catch (IllegalAccessException e) { return null; }
    }
}
