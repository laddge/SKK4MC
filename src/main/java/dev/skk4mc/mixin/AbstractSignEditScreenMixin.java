package dev.skk4mc.mixin;

import dev.skk4mc.CaretHint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.font.TextFieldHelper;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractSignEditScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 看板の文字を描く直前の変換行列から、カーソルの画面座標を求めて記録する。 */
@Mixin(AbstractSignEditScreen.class)
public abstract class AbstractSignEditScreenMixin extends Screen {
    @Shadow @Final private String[] messages;
    @Shadow private int line;
    @Shadow @Final protected SignBlockEntity sign;
    @Shadow private TextFieldHelper signField;

    protected AbstractSignEditScreenMixin(Component title) { super(title); }

    @Inject(method = "renderSignText",
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", shift = At.Shift.AFTER))
    private void skk4mc$captureCaret(GuiGraphics g, CallbackInfo ci) {
        if (signField == null || line < 0 || line >= messages.length) return;
        String s = messages[line] == null ? "" : messages[line];
        int cur = Math.max(0, Math.min(signField.getCursorPos(), s.length()));
        int lh = sign.getTextLineHeight();
        // バニラと同じ配置：各行は中央揃え、y = line * lh - 4 * lh / 2
        float x = -font.width(s) / 2 + font.width(s.substring(0, cur));
        float y = line * lh - 4 * lh / 2f;
        Matrix4f m = g.pose().last().pose();
        Vector4f a = m.transform(new Vector4f(x, y, 0, 1));
        Vector4f b = m.transform(new Vector4f(x, y + font.lineHeight, 0, 1));
        CaretHint.set(this, a.x, a.y, b.y);
    }
}
