package dev.skk4mc.mixin;

import dev.skk4mc.CaretHint;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookEditScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 本のカーソル位置（本の中の座標）を受け取り、画面座標にして記録する。 */
@Mixin(BookEditScreen.class)
public abstract class BookEditScreenMixin {
    @Inject(method = "renderCursor", at = @At("HEAD"))
    private void skk4mc$captureCaret(GuiGraphics g, @Coerce Object pos, boolean atEnd, CallbackInfo ci) {
        int[] p = CaretHint.readPos(pos);
        if (p == null) return;
        Screen self = (Screen) (Object) this;
        // バニラの convertLocalToScreen と同じ変換
        int x = p[0] + (self.width - 192) / 2 + 36;
        int y = p[1] + 32;
        CaretHint.set(self, x, y, y + 9);
    }
}
