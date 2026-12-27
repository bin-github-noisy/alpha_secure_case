package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.BackpackSlot;
import cn.blockforge.generated.alphasecurecase.CreativeSectionTabAccess;
import cn.blockforge.generated.alphasecurecase.ModCreativeTabs;
import cn.blockforge.generated.alphasecurecase.ScreenLayoutAccess;
import cn.blockforge.generated.alphasecurecase.SecureCaseLayout;
import cn.blockforge.generated.alphasecurecase.SecureCaseSlot;
import cn.blockforge.generated.alphasecurecase.SlotPositionAccess;
import cn.blockforge.generated.alphasecurecase.client.CreativeSectionBanners;
import cn.blockforge.generated.alphasecurecase.client.SecureCasePanelRenderer;
import java.util.Collection;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 创造模式物品栏的两个挂钩：
 * 1. 「物品栏」标签会用包装槽位把 InventoryMenu 的槽位重新排布到模型周围，原版规则会把追加的
 *    安全箱安装槽和背包槽压到快捷栏上。这里在标签切换后重新放置这两个槽位，并补画它们的格子底纹。
 *    箱内 / 包内物品格只在按 B / N 键打开的界面里显示。
 * 2. 「余烬携行」标签里的分段标记被替换成一整行的分组横幅（见 CreativeSectionBanners），
 *    页签切换或内容刷新之后把物品列表重新铺一次。
 */
@Mixin(CreativeModeInventoryScreen.class)
public abstract class CreativeModeInventoryScreenMixin implements CreativeSectionTabAccess {
    @Shadow
    private static CreativeModeTab selectedTab;

    @Shadow
    private float scrollOffs;

    @Override
    public boolean alphaSecureCase$isMainTab() {
        return ModCreativeTabs.isMainTab(selectedTab);
    }

    @Override
    public float alphaSecureCase$scrollOffs() {
        return this.scrollOffs;
    }

    @Inject(method = "selectTab", at = @At("RETURN"))
    private void alphaSecureCase$layoutCreativeSlots(CreativeModeTab tab, CallbackInfo ci) {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        // 分段横幅：本模组页签把分段标记换成整行横幅，其他页签清掉横幅状态
        alphaSecureCase$applySectionBanners(self);

        boolean inventoryTab = selectedTab != null && selectedTab.getType() == CreativeModeTab.Type.INVENTORY;
        if (!inventoryTab) {
            return;
        }

        AbstractContainerMenu menu = self.getMenu();
        for (Slot slot : menu.slots) {
            if (!(slot instanceof SlotWrapperAccess wrapper) || !(slot instanceof SlotPositionAccess position)) {
                continue;
            }
            Slot target = wrapper.alphaSecureCase$target();
            if (target instanceof SecureCaseSlot) {
                position.alphaSecureCase$setSlotPosition(
                        SecureCaseLayout.CREATIVE_SECURE_SLOT_X, SecureCaseLayout.CREATIVE_SECURE_SLOT_Y);
            } else if (target instanceof BackpackSlot) {
                position.alphaSecureCase$setSlotPosition(
                        SecureCaseLayout.CREATIVE_BACKPACK_SLOT_X, SecureCaseLayout.CREATIVE_BACKPACK_SLOT_Y);
            }
        }
    }

    /** 页签内容重建（例如注册表变化、数据包重载）后也要重新插一遍横幅。 */
    @Inject(method = "refreshCurrentTabContents", at = @At("RETURN"))
    private void alphaSecureCase$applySectionBannersOnRefresh(Collection<ItemStack> items, CallbackInfo ci) {
        alphaSecureCase$applySectionBanners((CreativeModeInventoryScreen) (Object) this);
    }

    private void alphaSecureCase$applySectionBanners(CreativeModeInventoryScreen self) {
        if (selectedTab == null || !(self.getMenu() instanceof CreativeModeInventoryScreen.ItemPickerMenu picker)) {
            CreativeSectionBanners.clear();
            return;
        }
        if (!CreativeSectionBanners.apply(picker, selectedTab)) {
            return;
        }
        // 插进了横幅行，总行数变了：按原来的滚动比例把可见行重新铺进槽位
        this.scrollOffs = Mth.clamp(this.scrollOffs, 0.0F, 1.0F);
        picker.scrollTo(this.scrollOffs);
    }

    @Inject(method = "extractBackground", at = @At("RETURN"))
    private void alphaSecureCase$drawSecureSlot(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick,
                                                CallbackInfo ci) {
        if (selectedTab == null || selectedTab.getType() != CreativeModeTab.Type.INVENTORY) {
            return;
        }
        ScreenLayoutAccess layout = (ScreenLayoutAccess) (Object) this;
        int lx = layout.alphaSecureCase$leftPos();
        int ty = layout.alphaSecureCase$topPos();
        SecureCasePanelRenderer.drawSlot(gui,
                lx + SecureCaseLayout.CREATIVE_SECURE_SLOT_X - 1,
                ty + SecureCaseLayout.CREATIVE_SECURE_SLOT_Y - 1, true);
        SecureCasePanelRenderer.drawSlot(gui,
                lx + SecureCaseLayout.CREATIVE_BACKPACK_SLOT_X - 1,
                ty + SecureCaseLayout.CREATIVE_BACKPACK_SLOT_Y - 1, true);
    }
}
