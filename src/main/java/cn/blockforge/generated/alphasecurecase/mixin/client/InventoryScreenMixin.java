package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.BackpackSlot;
import cn.blockforge.generated.alphasecurecase.ScreenLayoutAccess;
import cn.blockforge.generated.alphasecurecase.SecureCaseSlot;
import cn.blockforge.generated.alphasecurecase.client.SecureCasePanelRenderer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 背包界面保留两个自建安装槽：盾牌槽右侧的安全箱槽、盾牌槽上方的背包槽。
 * 箱内 / 包内储物格都由按 B / N 键打开的独立界面接管，背包保持原版 176x166 的外观。
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Inject(method = "extractBackground", at = @At("RETURN"))
    private void alphaSecureCase$drawSecureSlot(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick,
                                                CallbackInfo ci) {
        ScreenLayoutAccess layout = (ScreenLayoutAccess) (Object) this;
        int lx = layout.alphaSecureCase$leftPos();
        int ty = layout.alphaSecureCase$topPos();
        InventoryScreen self = (InventoryScreen) (Object) this;
        for (Slot slot : self.getMenu().slots) {
            // 这两个槽位原版背包贴图里没有，需要自己补画格子底纹
            if (slot instanceof SecureCaseSlot || slot instanceof BackpackSlot) {
                SecureCasePanelRenderer.drawSlot(gui, lx + slot.x - 1, ty + slot.y - 1, true);
            }
        }
    }
}
