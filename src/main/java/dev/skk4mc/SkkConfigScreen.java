package dev.skk4mc;

import dev.skk4mc.skk.SkkConfig;
import dev.skk4mc.skk.SkkEngine;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;

/** SKK4MC の設定画面。Modリストの「設定」ボタンか、割り当てたキーで開く。 */
public final class SkkConfigScreen extends Screen {
    private static final int W = 150, H = 20;
    private final Screen parent;
    private final SkkConfig cfg = Skk4mcClient.CONFIG;
    /** Sticky Shift のキー登録ボタン。押すと次に打った文字を待つ。 */
    private Button stickyButton;
    private boolean capturingSticky;

    public SkkConfigScreen(Screen parent) {
        super(Component.literal("SKK4MC 設定"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int left = width / 2 - W - 5, right = width / 2 + 5;
        int y = 36, step = 24;

        add(left, y, onOff("SKK入力", cfg.enabled, v -> cfg.enabled = v,
                "オフにすると、どの入力欄でもSKKが動かなくなります"));
        add(right, y, CycleButton.<SkkEngine.Mode>builder(m -> Component.literal(m.displayName))
                .withValues(SkkEngine.Mode.values())
                .withInitialValue(cfg.initialMode)
                .withTooltip(v -> tip("起動時（と下の設定がオンなら入力欄を開くたび）のモード"))
                .create(0, 0, W, H, Component.literal("初期モード"), (b, v) -> cfg.initialMode = v));
        y += step;

        add(left, y, onOff("開くたびに初期モード", cfg.resetModeOnOpen, v -> cfg.resetModeOnOpen = v,
                "チャットなどを開くたびに初期モードに戻します"));
        capturingSticky = false;
        stickyButton = Button.builder(Component.empty(), b -> { capturingSticky = true; updateStickyButton(); })
                .bounds(right, y, W, H)
                .tooltip(tip("このキーを押すと、次の1文字をShiftを押したものとして扱います。2回押すとそのキー自体を入力します。"
                        + "\nクリックしてから記号か数字のキーを押すと登録、Backspace / Delete でオフ、Esc で取り消し。"))
                .build();
        updateStickyButton();
        addRenderableWidget(stickyButton);
        y += step;

        add(left, y, CycleButton.<SkkConfig.EnterMode>builder(v ->
                        Component.literal(v == SkkConfig.EnterMode.COMMIT_ONLY ? "確定のみ" : "確定して送信"))
                .withValues(SkkConfig.EnterMode.COMMIT_ONLY, SkkConfig.EnterMode.COMMIT_AND_PASS)
                .withInitialValue(cfg.enterMode)
                .withTooltip(v -> tip(
                        "変換中に Enter を押したとき。「確定して送信」ならチャットはそのまま送信、本は改行します"))
                .create(0, 0, W, H, Component.literal("変換中のEnter"), (b, v) -> cfg.enterMode = v));
        add(right, y, CycleButton.<String>builder(Component::literal)
                .withValues(Arrays.asList(SkkConfig.PUNCT_CHOICES))
                .withInitialValue(cfg.punctuation)
                .create(0, 0, W, H, Component.literal("句読点"), (b, v) -> cfg.punctuation = v));
        y += step;

        add(left, y, CycleButton.<Integer>builder(v -> Component.literal(String.valueOf(v)))
                .withValues(List.of(1, 2, 3, 4, 5, 6, 7))
                .withInitialValue(cfg.inlineCount)
                .withTooltip(v -> tip("スペースで1つずつ出す候補の数。これより後は一覧から選びます"))
                .create(0, 0, W, H, Component.literal("1つずつ出す候補"), (b, v) -> cfg.inlineCount = v));
        add(right, y, CycleButton.<String>builder(Component::literal)
                .withValues(Arrays.asList(SkkConfig.SELECTION_CHOICES))
                .withInitialValue(cfg.selectionKeys)
                .create(0, 0, W, H, Component.literal("候補選択キー"), (b, v) -> cfg.selectionKeys = v));
        y += step;

        add(left, y, onOff("看板・本でも使う", cfg.signsAndBooks, v -> cfg.signsAndBooks = v, null));
        add(right, y, onOff("英字モードも表示", cfg.showIndicatorInAscii, v -> cfg.showIndicatorInAscii = v,
                "英字モードのときも入力欄の上に [SKK] と表示します"));
        y += step;

        add(left, y, onOff("インライン入力", cfg.inlinePreedit, v -> cfg.inlinePreedit = v,
                "▽▼の未確定文字列を入力欄の中に直接表示します。オフにすると入力欄の上に浮かせて表示します"));
        y += step + 8;

        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 100, Math.min(y, height - 28), 200, 20).build());
    }

    private void add(int x, int y, CycleButton<?> button) {
        button.setX(x);
        button.setY(y);
        addRenderableWidget(button);
    }

    private static CycleButton<Boolean> onOff(String label, boolean value, Consumer<Boolean> set, String tooltip) {
        CycleButton.Builder<Boolean> b = CycleButton.onOffBuilder(value);
        if (tooltip != null) b = b.withTooltip(v -> tip(tooltip));
        return b.create(0, 0, W, H, Component.literal(label), (btn, v) -> set.accept(v));
    }

    private void updateStickyButton() {
        Component value = capturingSticky
                ? Component.literal("> キーを押す <").withStyle(ChatFormatting.YELLOW)
                : Component.literal(cfg.stickyKey.isEmpty() ? "オフ" : cfg.stickyKey);
        stickyButton.setMessage(Component.literal("Sticky Shift: ").append(value));
    }

    private void finishStickyCapture(String key) {
        if (key != null) cfg.stickyKey = key;
        capturingSticky = false;
        updateStickyButton();
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (capturingSticky) {
            // 文字そのものは charTyped で受け取る。ここでは特殊キーだけ扱い、他の操作（Esc で閉じるなど）を止める
            switch (keyCode) {
                case GLFW.GLFW_KEY_ESCAPE -> finishStickyCapture(null);
                case GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_DELETE -> finishStickyCapture("");
                default -> {}
            }
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (capturingSticky) {
            // 英字・空白などは使えないので、使える文字が来るまで待ち続ける
            if (SkkConfig.isValidStickyKey(c)) finishStickyCapture(String.valueOf(c));
            return true;
        }
        return super.charTyped(c, modifiers);
    }

    private static Tooltip tip(String text) { return Tooltip.create(Component.literal(text)); }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        g.drawCenteredString(font, title, width / 2, 14, 0xFFFFFF);
        super.render(g, mouseX, mouseY, partialTick);
    }

    @Override
    public void onClose() {
        cfg.save();
        if (minecraft != null) minecraft.setScreen(parent);
    }
}
