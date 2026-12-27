package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigMenu;
import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 按 V 键打开的防弹胸挂界面，沿用安全箱的紫金废土面板画风。 */
public final class ChestRigScreen extends AbstractContainerScreen<ChestRigMenu> {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    private static final Component PLATE_LABEL =
            Component.translatable("gui.alpha_secure_case.chest_rig_plates");
    private static final Component STORAGE_LABEL =
            Component.translatable("gui.alpha_secure_case.chest_rig_storage");

    public ChestRigScreen(ChestRigMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, ChestRigMenu.IMAGE_WIDTH, menu.imageHeight());
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelX = ChestRigMenu.INV_X;
        this.inventoryLabelY = menu.inventoryY() - 10;
        LOGGER.info("Opened the chest rig screen");
    }

    @Override
    public void removed() {
        LOGGER.info("Closed the chest rig screen");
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

    @Override
    protected void extractLabels(GuiGraphicsExtractor gui, int mouseX, int mouseY) {
        gui.text(this.font, this.title, this.titleLabelX, this.titleLabelY,
                SecureCasePanelRenderer.COLOR_LABEL, false);
        gui.text(this.font, PLATE_LABEL, ChestRigMenu.plateLabelX(), ChestRigMenu.plateLabelY(),
                SecureCasePanelRenderer.COLOR_LABEL, false);
        gui.text(this.font, STORAGE_LABEL, ChestRigMenu.storageLabelX(), ChestRigMenu.storageLabelY(),
                SecureCasePanelRenderer.COLOR_LABEL, false);
        gui.text(this.font, this.playerInventoryTitle, this.inventoryLabelX, this.inventoryLabelY,
                SecureCasePanelRenderer.COLOR_LABEL, false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
