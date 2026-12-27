package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.PouchMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** 拿在手上右键打开的针剂包界面，沿用安全箱的紫金废土面板画风。 */
public final class PouchScreen extends AbstractContainerScreen<PouchMenu> {
    public PouchScreen(PouchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, PouchMenu.IMAGE_WIDTH, PouchMenu.imageHeight());
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelX = PouchMenu.INV_X;
        this.inventoryLabelY = PouchMenu.invRowsY() - 10;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(gui, mouseX, mouseY, partialTick);
        int left = this.leftPos;
        int top = this.topPos;
        SecureCasePanelRenderer.drawPanel(gui, left, top, left + this.imageWidth, top + this.imageHeight);
        gui.fill(left, top, left + 1, top + this.imageHeight, SecureCasePanelRenderer.COLOR_OUTLINE);
        for (Slot slot : this.menu.slots) {
            SecureCasePanelRenderer.drawSlot(gui, left + slot.x - 1, top + slot.y - 1, true);
        }
    }

    /** 紫底上原版的深灰文字看不清，这里改用金色重画界面标题和「物品栏」标题。 */
    @Override
    protected void extractLabels(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        gui.text(this.font, this.title, this.titleLabelX, this.titleLabelY,
                SecureCasePanelRenderer.COLOR_LABEL, false);
        gui.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                SecureCasePanelRenderer.COLOR_LABEL, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
