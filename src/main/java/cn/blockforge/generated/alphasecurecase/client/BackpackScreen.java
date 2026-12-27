package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.BackpackItem;
import cn.blockforge.generated.alphasecurecase.BackpackMenu;
import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import cn.blockforge.generated.alphasecurecase.ModNetworking;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 按 N 键打开的背包界面，沿用安全箱的紫金废土面板画风。
 * 背包可以套包（最多 3 层）：按住 Ctrl 左键点包里的背包就打开下一层，按 Esc 回到上一层。
 */
public final class BackpackScreen extends AbstractContainerScreen<BackpackMenu> {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    public BackpackScreen(BackpackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, menu.imageWidth(), menu.imageHeight());
        this.titleLabelX = 8;
        this.titleLabelY = 8;
        this.inventoryLabelX = menu.inventoryX();
        this.inventoryLabelY = menu.inventoryY() - 10;
        LOGGER.info("Opened the backpack screen (layer {}, path {})",
                menu.path().size() + 1, menu.path());
    }

    @Override
    public void removed() {
        LOGGER.info("Closed the backpack screen");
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

    /** 按住 Ctrl 左键点包里的背包，继续打开套在里面的下一层（最多 3 层）。 */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0 && event.hasControlDown() && this.hoveredSlot != null) {
            Slot slot = this.hoveredSlot;
            ItemStack stack = slot.getItem();
            if (slot.container == this.menu.storage() && slot.index >= 0
                    && slot.index < this.menu.slotCount()
                    && stack.getItem() instanceof BackpackItem) {
                List<Integer> nested = new ArrayList<>(this.menu.path());
                nested.add(slot.index);
                if (nested.size() + 1 <= BackpackItem.MAX_NESTING_DEPTH) {
                    ClientPlayNetworking.send(new ModNetworking.OpenBackpackPayload(nested));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** 打开的是套在里面的背包时，按 Esc 先退回到上一层，而不是直接关掉整个界面。 */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isEscape() && !this.menu.path().isEmpty()) {
            List<Integer> parent = new ArrayList<>(this.menu.path());
            parent.remove(parent.size() - 1);
            ClientPlayNetworking.send(new ModNetworking.OpenBackpackPayload(parent));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
