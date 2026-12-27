package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import cn.blockforge.generated.alphasecurecase.SecureCaseScreenMenu;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 按 B 键直接打开的安全箱界面。 */
public final class SecureCaseScreen extends AbstractContainerScreen<SecureCaseScreenMenu> {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    public SecureCaseScreen(SecureCaseScreenMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, SecureCaseScreenMenu.IMAGE_WIDTH,
                SecureCaseScreenMenu.imageHeight(menu.gridHeight()));
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelX = SecureCaseScreenMenu.INV_X;
        this.inventoryLabelY = SecureCaseScreenMenu.invRowsY(menu.gridHeight()) - 10;
        LOGGER.info("Opened the secure case screen ({}x{})", menu.gridWidth(), menu.gridHeight());
    }

    @Override
    public void removed() {
        LOGGER.info("Closed the secure case screen");
        super.removed();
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
