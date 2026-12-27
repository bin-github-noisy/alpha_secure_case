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

/** 按 B 键直接打开的安全箱界面菜单：上方是当前安全箱的储物格，下方是玩家背包。 */
public final class SecureCaseScreenMenu extends AbstractContainerMenu {
    public static final int IMAGE_WIDTH = 176;
    public static final int INV_X = 8;
    public static final int GRID_Y = 20;
    public static final int INV_ROW_WIDTH = 162;

    /** 主网格和侧袋之间多留出的缝隙（像素）。 */
    public static final int POCKET_GAP = 4;

    /** 服务端打开界面时随菜单类型同步给客户端的尺寸信息，保证两端槽位布局一致。 */
    public record ScreenData(int width, int height, int extraWidth, int extraHeight) {
        public ScreenData {
            if (extraWidth < 0 || extraHeight < 0 || extraHeight > height) {
                extraWidth = 0;
                extraHeight = 0;
            }
        }

        public boolean hasPocket() {
            return this.extraWidth > 0 && this.extraHeight > 0;
        }

        /** 侧袋在竖直方向相对主网格居中。 */
        public int pocketRowStart() {
            return Math.max(0, (this.height - this.extraHeight) / 2);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, ScreenData> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ScreenData::width,
                ByteBufCodecs.VAR_INT, ScreenData::height,
                ByteBufCodecs.VAR_INT, ScreenData::extraWidth,
                ByteBufCodecs.VAR_INT, ScreenData::extraHeight,
                ScreenData::new);
    }

    private static ExtendedMenuType<SecureCaseScreenMenu, ScreenData> menuType;

    private final SecureCaseStorage storage;
    private final int gridWidth;
    private final int gridHeight;
    private final int caseSlotCount;

    public SecureCaseScreenMenu(int syncId, Inventory inventory, ScreenData data) {
        super(menuType(), syncId);
        this.gridWidth = Math.max(1, data.width());
        this.gridHeight = Math.max(1, data.height());
        SecureCaseContainer caseContainer = new SecureCaseContainer(inventory.player);
        this.storage = new SecureCaseStorage(caseContainer,
                ModRegistry.maxStorageWidth(), ModRegistry.maxStorageHeight());
        int gridX = gridX(this.gridWidth, data.hasPocket() ? data.extraWidth() : 0);
        for (int column = 0; column < this.gridWidth; column++) {
            for (int row = 0; row < this.gridHeight; row++) {
                int index = column * ModRegistry.maxStorageHeight() + row;
                this.addSlot(new SecureCaseStorageSlot(this.storage, index,
                        gridX + column * SecureCaseLayout.STEP, GRID_Y + row * SecureCaseLayout.STEP, true));
            }
        }
        int pocketX = gridX + this.gridWidth * SecureCaseLayout.STEP + POCKET_GAP;
        int pocketRowStart = data.pocketRowStart();
        for (int column = 0; column < data.extraWidth(); column++) {
            for (int row = 0; row < data.extraHeight(); row++) {
                int storageColumn = this.gridWidth + column;
                int storageRow = pocketRowStart + row;
                int index = storageColumn * ModRegistry.maxStorageHeight() + storageRow;
                this.addSlot(new SecureCaseStorageSlot(this.storage, index,
                        pocketX + column * SecureCaseLayout.STEP, GRID_Y + storageRow * SecureCaseLayout.STEP, true));
            }
        }
        this.caseSlotCount = this.gridWidth * this.gridHeight
                + data.extraWidth() * data.extraHeight();
        this.addStandardInventorySlots(inventory, INV_X, invRowsY(this.gridHeight));
    }

    /** 在公共初始化阶段调用，注册安全箱界面菜单类型。 */
    public static void init() {
        menuType();
    }

    public static ExtendedMenuType<SecureCaseScreenMenu, ScreenData> menuType() {
        if (menuType == null) {
            menuType = Registry.register(BuiltInRegistries.MENU, ModRegistry.id("secure_case"),
                    new ExtendedMenuType<SecureCaseScreenMenu, ScreenData>(
                            SecureCaseScreenMenu::new, ScreenData.CODEC));
        }
        return menuType;
    }

    public static int gridX(int gridWidth) {
        return gridX(gridWidth, 0);
    }

    /** 主网格（外加右侧侧袋列）整体水平居中后的左边缘。 */
    public static int gridX(int gridWidth, int pocketColumns) {
        int total = gridWidth * SecureCaseLayout.STEP
                + (pocketColumns > 0 ? POCKET_GAP + pocketColumns * SecureCaseLayout.STEP : 0);
        return INV_X + (INV_ROW_WIDTH - total) / 2;
    }

    public static int invRowsY(int gridHeight) {
        return GRID_Y + gridHeight * SecureCaseLayout.STEP + 12;
    }

    public static int imageHeight(int gridHeight) {
        return invRowsY(gridHeight) + 58 + 18 + 8;
    }

    public int gridWidth() {
        return this.gridWidth;
    }

    public int gridHeight() {
        return this.gridHeight;
    }

    public int caseSlotCount() {
        return this.caseSlotCount;
    }

    public SecureCaseStorage storage() {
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
        if (index < this.caseSlotCount) {
            if (!this.moveItemStackTo(stack, this.caseSlotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, this.caseSlotCount, false)) {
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
        return true;
    }
}
