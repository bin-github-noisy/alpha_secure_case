package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.ChestRigWheel;
import cn.blockforge.generated.alphasecurecase.ModNetworking;
import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/** 按住轮盘键，指向一格后松开或左击。圆心、右键和 Esc 均可取消。 */
public final class ItemWheelScreen extends Screen {
    private static final int PAGE_SIZE = 16;
    private static final int SLOT_SIZE = 18;
    private static final int DEAD_ZONE = 16;
    private static final int COLOR_RING = 0xDA260E20;
    private static final int COLOR_RING_EDGE = 0xFF694B33;
    private static final int COLOR_HOLE = 0xE0160815;
    private static final int COLOR_HIGHLIGHT = 0x66C8A24A;
    private static final int COLOR_HIGHLIGHT_EDGE = 0xFFFFCD62;
    private static final int COLOR_TEXT = 0xFFFFDB97;
    private static final int COLOR_HINT = 0xFFE6D7BE;

    private final List<ChestRigWheel.Entry> entries;
    private final int pages;
    private int page;

    public ItemWheelScreen(List<ChestRigWheel.Entry> entries) {
        super(Component.translatable("gui.alpha_secure_case.rig_wheel"));
        this.entries = entries;
        this.pages = Math.ceilDiv(entries.size(), PAGE_SIZE);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean isInGameUi() {
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(gui, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        int centerY = this.height / 2;
        int radius = Math.clamp(Math.min(this.width, this.height) / 2 - 47, 68, 86);
        int outer = radius + 18;
        int selected = selection(mouseX, mouseY);
        int count = pageSize();
        fillCircle(gui, centerX, centerY, outer + 1, COLOR_RING_EDGE);
        fillCircle(gui, centerX, centerY, outer, COLOR_RING);
        fillCircle(gui, centerX, centerY, radius - 18, COLOR_HOLE);

        for (int index = 0; index < count; index++) {
            int entryIndex = page * PAGE_SIZE + index;
            ChestRigWheel.Entry entry = entries.get(entryIndex);
            double angle = -Math.PI / 2.0 + (2.0 * Math.PI * index) / count;
            int left = centerX + (int) Math.round(Math.cos(angle) * radius) - SLOT_SIZE / 2;
            int top = centerY + (int) Math.round(Math.sin(angle) * radius) - SLOT_SIZE / 2;
            if (entryIndex == selected) {
                gui.fill(left - 1, top - 1, left + SLOT_SIZE + 1, top + SLOT_SIZE + 1, COLOR_HIGHLIGHT_EDGE);
            }
            SecureCasePanelRenderer.drawSlot(gui, left, top, true);
            if (entryIndex == selected) {
                gui.fill(left + 1, top + 1, left + SLOT_SIZE - 1, top + SLOT_SIZE - 1, COLOR_HIGHLIGHT);
            }
            if (entry.isStow()) {
                // 空格只画加号，主手预览只在指向此格时显示在圆心。
                gui.fill(left + 4, top + 8, left + 14, top + 10, COLOR_HIGHLIGHT_EDGE);
                gui.fill(left + 8, top + 4, left + 10, top + 14, COLOR_HIGHLIGHT_EDGE);
            } else {
                gui.item(entry.stack(), left + 1, top + 1);
                gui.itemDecorations(this.font, entry.stack(), left + 1, top + 1);
            }
        }

        gui.centeredText(this.font, this.title, centerX, centerY - 26, COLOR_TEXT);
        String hintKey = "gui.alpha_secure_case.rig_wheel_hint";
        if (selected >= 0) {
            ChestRigWheel.Entry entry = entries.get(selected);
            ItemStack choice = entry.stack();
            if (entry.isStow()) {
                hintKey = "gui.alpha_secure_case.rig_wheel_stow";
            } else if (ChestRigWheel.isTaczGun(choice)) {
                hintKey = "gui.alpha_secure_case.rig_wheel_gun";
            } else if (this.minecraft.player != null && ChestRigWheel.requiresHold(choice, this.minecraft.player)) {
                hintKey = this.minecraft.player.getMainHandItem().isEmpty()
                        ? "gui.alpha_secure_case.rig_wheel_take" : "gui.alpha_secure_case.rig_wheel_swap";
            }
            gui.item(choice, centerX - 8, centerY - 8);
            gui.centeredText(this.font, this.font.plainSubstrByWidth(choice.getHoverName().getString(), this.width - 12),
                    centerX, centerY + outer + 5, COLOR_TEXT);
        } else {
            gui.centeredText(this.font, "×", centerX, centerY - 4, COLOR_HINT);
        }
        if (pages > 1) {
            gui.centeredText(this.font, Component.translatable("gui.alpha_secure_case.rig_wheel_page", page + 1, pages),
                    centerX, centerY + 18, COLOR_HINT);
        }
        Component hint = Component.translatable(hintKey, AlphaSecureCaseClient.wheelKeyName());
        gui.centeredText(this.font, hint, centerX, centerY + outer + 17, COLOR_HINT);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (AlphaSecureCaseClient.wheelKeyMatches(event)) {
            // 快速甩动时最后一帧的高亮可能落后于鼠标，松开时重新取坐标。
            var window = this.minecraft.getWindow();
            useSelected(this.minecraft.mouseHandler.getScaledXPos(window), this.minecraft.mouseHandler.getScaledYPos(window));
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (AlphaSecureCaseClient.wheelKeyMatches(event)) {
            useSelected(event.x(), event.y());
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            useSelected(event.x(), event.y());
            return true;
        }
        if (event.button() == 1) {
            this.onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (pages > 1 && vertical != 0) {
            page = Math.floorMod(page + (vertical > 0 ? -1 : 1), pages);
        }
        return true;
    }

    private void useSelected(double x, double y) {
        int selected = selection(x, y);
        if (selected >= 0 && this.minecraft.player != null) {
            ChestRigWheel.Entry choice = entries.get(selected);
            ItemStack rig = this.minecraft.player.getItemBySlot(EquipmentSlot.CHEST);
            ItemStack current = this.minecraft.player.getMainHandItem();
            if (!choice.isStow()) {
                var slots = ChestRigItem.slotsOf(rig);
                current = choice.slot() < slots.size() ? slots.get(choice.slot()) : ItemStack.EMPTY;
            }
            if (rig.getItem() instanceof ChestRigItem && ItemStack.matches(current, choice.stack())) {
                HashedStack expected = HashedStack.create(choice.stack(),
                        this.minecraft.player.connection.decoratedHashOpsGenenerator());
                ClientPlayNetworking.send(new ModNetworking.UseChestRigItemPayload(choice.slot(), expected));
            } else {
                this.minecraft.player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_changed"));
            }
        }
        this.onClose();
    }

    private int pageSize() {
        return Math.min(PAGE_SIZE, entries.size() - page * PAGE_SIZE);
    }

    /** 正上方是本页第一格，顺时针排列；返回的是完整列表中的位置而不是胸挂格号。 */
    private int selection(double mouseX, double mouseY) {
        int count = pageSize();
        double dx = mouseX - this.width / 2;
        double dy = mouseY - this.height / 2;
        if (count == 0 || dx * dx + dy * dy < DEAD_ZONE * DEAD_ZONE) {
            return -1;
        }
        // 只有收纳格时仍需明确指向上方，不能把任意方向的移动都当作收纳。
        if (count == 1 && entries.get(page * PAGE_SIZE).isStow() && -dy < Math.abs(dx)) {
            return -1;
        }
        double angle = Math.atan2(dy, dx) + Math.PI / 2.0;
        int index = (int) Math.round(angle * count / (2.0 * Math.PI));
        return page * PAGE_SIZE + Math.floorMod(index, count);
    }

    private static void fillCircle(GuiGraphicsExtractor gui, int centerX, int centerY, int radius, int color) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.sqrt((double) radius * radius - (double) dy * dy);
            gui.fill(centerX - half, centerY + dy, centerX + half + 1, centerY + dy + 1, color);
        }
    }
}
