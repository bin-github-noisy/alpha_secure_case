package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 拿在手上右键打开的针剂包界面：上方 3×3 过滤储物格，下方是玩家背包。 */
public final class PouchMenu extends AbstractContainerMenu {
    public static final int IMAGE_WIDTH = 176;
    public static final int INV_X = 8;
    public static final int GRID_Y = 20;
    public static final int INV_ROW_WIDTH = 162;
    public static final int COLUMNS = InjectorPouchItem.COLUMNS;
    public static final int ROWS = InjectorPouchItem.ROWS;
    public static final int SLOT_COUNT = InjectorPouchItem.SLOTS;

    /** 服务端打开界面时告诉客户端针剂包在玩家背包的哪一格。 */
    public record PouchData(int inventorySlot) {
        public static final StreamCodec<RegistryFriendlyByteBuf, PouchData> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, PouchData::inventorySlot, PouchData::new);
    }

    private static ExtendedMenuType<PouchMenu, PouchData> menuType;

    private final Inventory inventory;
    private final int inventorySlot;
    private final PouchStorage storage;

    public PouchMenu(int syncId, Inventory inventory, PouchData data) {
        super(menuType(), syncId);
        this.inventory = inventory;
        this.inventorySlot = data.inventorySlot();
        this.storage = new PouchStorage(inventory, this.inventorySlot);
        int gridX = gridX();
        for (int column = 0; column < COLUMNS; column++) {
            for (int row = 0; row < ROWS; row++) {
                int index = column * ROWS + row;
                this.addSlot(new PouchStorageSlot(this.storage, index,
                        gridX + column * SecureCaseLayout.STEP,
                        GRID_Y + row * SecureCaseLayout.STEP));
            }
        }
        this.addStandardInventorySlots(inventory, INV_X, invRowsY());
    }

    /** 在公共初始化阶段调用，注册针剂包界面菜单类型。 */
    public static void init() {
        menuType();
    }

    public static ExtendedMenuType<PouchMenu, PouchData> menuType() {
        if (menuType == null) {
            menuType = Registry.register(BuiltInRegistries.MENU, ModRegistry.id("injector_pouch"),
                    new ExtendedMenuType<PouchMenu, PouchData>(PouchMenu::new, PouchData.CODEC));
        }
        return menuType;
    }

    public static int gridX() {
        return INV_X + (INV_ROW_WIDTH - COLUMNS * SecureCaseLayout.STEP) / 2;
    }

    public static int invRowsY() {
        return GRID_Y + ROWS * SecureCaseLayout.STEP + 12;
    }

    public static int imageHeight() {
        return invRowsY() + 58 + 18 + 8;
    }

    public int inventorySlot() {
        return this.inventorySlot;
    }

    public PouchStorage storage() {
        return this.storage;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < SLOT_COUNT) {
            if (!this.moveItemStackTo(stack, SLOT_COUNT, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, SLOT_COUNT, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.set(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.inventory.player == player && this.storage.stillValid(player);
    }
}
