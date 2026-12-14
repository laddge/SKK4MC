package dev.skk4mc;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import net.minecraft.network.chat.contents.TranslatableContents;

import java.lang.reflect.Field;
import java.util.List;

/**
 * SKKの入力先。確定文字の書き込みと、インライン表示用の「範囲の置き換え」を提供する。
 * EditBox（チャット欄など）と、看板・本の TextFieldHelper に対応。
 */
abstract class InputTarget {
    /** 確定文字列を書き込む。 */
    abstract void commit(String s);

    /** インライン表示ができるか。 */
    abstract boolean supportsInline();

    abstract int cursor();

    /** [start, end) を s に置き換え、実際に入った文字数を返す（長さ制限で切られることがある）。 */
    abstract int replace(int start, int end, String s);

    /** 位置 start から len 文字を返す。取れなければ null。 */
    String textAt(int start, int len) { return null; }

    static InputTarget of(Object o) {
        if (o instanceof EditBox box) return new Box(box);
        if (o instanceof Screen screen) return new Helper(screen);
        return null;
    }

    // ───────── EditBox ─────────
    private static final class Box extends InputTarget {
        private final EditBox box;
        Box(EditBox box) { this.box = box; }

        @Override void commit(String s) { box.insertText(s); }
        @Override boolean supportsInline() { return true; }
        @Override int cursor() { return box.getCursorPosition(); }

        @Override int replace(int start, int end, String s) {
            box.setCursorPosition(end);
            box.setHighlightPos(start);
            box.insertText(s);  // 選択範囲を置き換える（最大長で切られる）
            return Math.max(0, box.getCursorPosition() - start);
        }

        @Override String textAt(int start, int len) {
            String v = box.getValue();
            return start >= 0 && start + len <= v.length() ? v.substring(start, start + len) : null;
        }
    }

    // ───────── 看板・本 ─────────
    private static final class Helper extends InputTarget {
        private final Screen screen;
        Helper(Screen screen) { this.screen = screen; }

        /** 今使われている TextFieldHelper。本は署名中ならタイトル欄（宣言順で2つ目）。 */
        private TextFieldHelper helper() {
            List<Field> fs = Reflect.instanceFields(screen.getClass(), TextFieldHelper.class);
            if (fs.isEmpty()) return null;
            int i = screen instanceof BookEditScreen && bookSigning() && fs.size() >= 2 ? 1 : 0;
            return Reflect.get(fs.get(i), screen) instanceof TextFieldHelper h ? h : null;
        }

        /** 本の署名画面か：「署名して閉じる」ボタンが見えているかで判定。 */
        private boolean bookSigning() {
            for (GuiEventListener l : screen.children()) {
                if (l instanceof AbstractWidget w && w.visible
                        && w.getMessage().getContents() instanceof TranslatableContents tc
                        && tc.getKey().equals("book.finalizeButton")) return true;
            }
            return false;
        }

        @Override void commit(String s) {
            TextFieldHelper h = helper();
            for (int i = 0; i < s.length(); i++) {
                // 1文字ずつ：入りきらない分だけ落ちる
                if (h != null) h.insertText(String.valueOf(s.charAt(i)));
                else screen.charTyped(s.charAt(i), 0);
            }
        }

        @Override boolean supportsInline() { return helper() != null; }

        @Override int cursor() {
            TextFieldHelper h = helper();
            return h == null ? 0 : h.getCursorPos();
        }

        @Override int replace(int start, int end, String s) {
            TextFieldHelper h = helper();
            if (h == null) return 0;
            if (end > start) {           // 消す（短くなるので必ず通る）
                h.setSelectionRange(start, end);
                h.insertText("");
            }
            // 看板の幅や本の文字数を超える書き込みは丸ごと拒否されるので、
            // 1文字ずつ入れて、入る所まで入れる
            h.setSelectionRange(start, start);
            int n = 0;
            for (int i = 0; i < s.length(); i++) {
                int before = h.getCursorPos();
                h.insertText(String.valueOf(s.charAt(i)));
                if (h.getCursorPos() == before) break;
                n++;
            }
            return n;
        }
    }
}
