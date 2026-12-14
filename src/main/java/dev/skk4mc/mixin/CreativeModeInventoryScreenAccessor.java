package dev.skk4mc.mixin;

import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** クリエイティブ画面の private な検索更新メソッドを呼ぶための窓口。 */
@Mixin(CreativeModeInventoryScreen.class)
public interface CreativeModeInventoryScreenAccessor {
    @Invoker("refreshSearchResults")
    void skk4mc$refreshSearchResults();
}
