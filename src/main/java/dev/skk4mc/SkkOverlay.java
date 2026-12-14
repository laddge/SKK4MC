package dev.skk4mc;

import dev.skk4mc.skk.SkkEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;

import java.util.ArrayList;
import java.util.List;

/**
 * モード表示・▽▼の未確定文字列・候補一覧を描く。
 * EditBox ならカーソルの上（上に余白が無ければ下）、看板・本なら画面上部中央に出す。
 */
final class SkkOverlay {
    private static final int LINE_H = 12;
    private static final int BG = 0xE0101010;
    private static final int MODE_COLOR = 0xFF55FFFF;
    private static final int PREEDIT_COLOR = 0xFFFFFF55;
    private static final int TEXT_COLOR = 0xFFFFFFFF;

    private SkkOverlay() {}

    static void render(GuiGraphics g, Screen screen, Object target) {
        SkkEngine e = Skk4mcClient.ENGINE;
        boolean own = Skk4mcClient.owner() == target;
        boolean inline = Skk4mcClient.inlineActive(target);
        // インライン時は未確定文字列は入力欄の中にあるので、ここではモードだけ出す。
        // ただし入力欄に入りきらなかったときは、全体をここにも出す
        String preedit = own && (!inline || Skk4mcClient.inlineTruncated()) ? e.preedit() : "";
        if (e.mode() == SkkEngine.Mode.ASCII && !(own && e.isBusy())
                && !Skk4mcClient.CONFIG.showIndicatorInAscii) return;

        Font font = Minecraft.getInstance().font;
        String label = "[" + e.modeLabel() + "]";
        int labelW = font.width(label) + 4;
        int mainW = labelW + font.width(preedit);

        // 上から順に：候補一覧、辞書登録、[モード]▽未確定
        List<String> extra = new ArrayList<>();
        if (own) {
            String cand = e.candidateLine();
            String reg = e.registerLine();
            if (cand != null) extra.add(cand);
            if (reg != null) extra.add(reg);
        }
        Placement at = place(screen, target, (extra.size() + 1) * LINE_H);

        g.pose().pushPose();
        g.pose().translate(0, 0, 400);

        int y = at.top();
        for (String s : extra) {
            int w = font.width(s);
            int x = clampX(at.centered() ? at.anchorX() - w / 2 : at.anchorX(), w, screen);
            background(g, x, y, w);
            g.drawString(font, s, x, y + 1, TEXT_COLOR, false);
            y += LINE_H;
        }

        int x = clampX(at.centered() ? at.anchorX() - mainW / 2 : at.anchorX() - labelW, mainW, screen);
        background(g, x, y, mainW);
        g.drawString(font, label, x, y + 1, MODE_COLOR, false);
        if (!preedit.isEmpty()) {
            int px = x + labelW;
            g.drawString(font, preedit, px, y + 1, PREEDIT_COLOR, false);
            g.fill(px, y + LINE_H - 2, px + font.width(preedit), y + LINE_H - 1, PREEDIT_COLOR); // 下線
        }
        g.pose().popPose();
    }

    /** 表示位置。top は一番上の行、anchorX は行の左端の基準（centered なら中心）。 */
    private record Placement(int top, int anchorX, boolean centered) {}

    /** 高さ height の表示を置く場所を決める。 */
    private static Placement place(Screen screen, Object target, int height) {
        if (target instanceof EditBox box) {
            // カーソルの上（上に余白が無ければ下）
            boolean above = box.getY() > height + 4;
            int top = above ? box.getY() - 2 - height : box.getY() + box.getHeight() + 2;
            int cx = box.getScreenX(box.getCursorPosition());
            return new Placement(top, Math.max(box.getX(), Math.min(cx, box.getX() + box.getWidth())), false);
        }
        if (CaretHint.has(screen)) {
            // 看板・本：Mixin が記録したカーソルの画面座標。書き終えた上の行を隠さないよう、
            // IME の候補窓と同じくカーソルの下に出す（下に余白が無ければ上）
            boolean below = CaretHint.bottom + 2 + height < screen.height;
            int top = below ? Math.round(CaretHint.bottom) + 2 : Math.round(CaretHint.top) - 2 - height;
            return new Placement(top, Math.round(CaretHint.x), false);
        }
        // 本の署名画面（タイトル欄は y=50 付近、本の中央）
        if (screen instanceof BookEditScreen) return new Placement(50 - 2 - height, screen.width / 2, true);
        // 位置が取れなかったときは画面上部中央
        return new Placement(4, screen.width / 2, true);
    }

    private static void background(GuiGraphics g, int x, int y, int width) {
        g.fill(x - 2, y - 1, x + width + 2, y + LINE_H - 1, BG);
    }

    private static int clampX(int x, int width, Screen screen) {
        return Math.max(2, Math.min(x, screen.width - width - 4));
    }
}
