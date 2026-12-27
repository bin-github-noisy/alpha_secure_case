package cn.blockforge.generated.alphasecurecase;

import cn.blockforge.generated.alphasecurecase.ChestRigItem.Compartment;
import java.util.ArrayList;
import java.util.List;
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

/**
 * 按 V 键打开的防弹胸挂界面：上方两个防弹插板槽，下方按胸挂自己的分区排布储物格
 * （TV-115B 是 3×3 单仓，FCPC V6 是 3×2 + 4×2 并排两仓，MBSS 是 4×3 单仓，
 * Stich Profi mod.2 是 4×3 + 2×1 并排两仓，6B45 通用是 4×4 单仓），再下面是玩家物品栏。
 * 胸挂必须穿在胸甲槽里才能打开；界面直接读写胸甲槽那件胸挂物品里的 container 组件。
 * 分区尺寸由服务端打开界面时随菜单数据一起同步，保证两端槽位布局一致。
 */
public final class ChestRigMenu extends AbstractContainerMenu {
    public static final int IMAGE_WIDTH = 176;
    public static final int INV_X = 8;
    public static final int INV_ROW_WIDTH = 162;
    public static final int PLATE_Y = 22;
    public static final int GRID_Y = 58;
    public static final int PLATE_GAP = 4;
    /** 多个储物分区之间留出的间隔（像素）。 */
    public static final int COMPARTMENT_GAP = 4;

    /** 界面把胸挂的储物分区尺寸同步给客户端，保证两端槽位布局一致。 */
    public record RigData(List<Compartment> compartments) {
        public RigData {
            if (compartments == null || compartments.isEmpty()) {
                compartments = List.of(new Compartment(3, 3));
            }
            compartments = List.copyOf(compartments);
        }

        public int storageSlots() {
            int total = 0;
            for (Compartment compartment : this.compartments) {
                total += compartment.slots();
            }
            return total;
        }

        public int slotCount() {
            return ChestRigItem.PLATE_SLOTS + storageSlots();
        }

        /** 把分区列表展平成 [列数, 行数, 列数, 行数, ...]，方便网络同步。 */
        private List<Integer> flatCompartments() {
            List<Integer> flat = new ArrayList<>();
            for (Compartment compartment : this.compartments) {
                flat.add(compartment.columns());
                flat.add(compartment.rows());
            }
            return flat;
        }

        private static RigData fromFlat(List<Integer> flat) {
            List<Compartment> restored = new ArrayList<>();
            for (int i = 0; i + 1 < flat.size(); i += 2) {
                restored.add(new Compartment(flat.get(i), flat.get(i + 1)));
            }
            return new RigData(restored);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, RigData> CODEC = StreamCodec.composite(
                ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.VAR_INT), RigData::flatCompartments,
                RigData::fromFlat);
    }

    private static ExtendedMenuType<ChestRigMenu, RigData> menuType;

    private final Inventory inventory;
    private final ChestRigStorage storage;
    private final List<Compartment> compartments;
    private final int slotCount;
    private final int inventoryY;

    public ChestRigMenu(int syncId, Inventory inventory, RigData data) {
        super(menuType(), syncId);
        this.inventory = inventory;
        this.compartments = data.compartments();
        this.slotCount = data.slotCount();
        this.storage = new ChestRigStorage(inventory.player, this.slotCount);

        int plateWidth = ChestRigItem.PLATE_SLOTS * SecureCaseLayout.STEP
                + (ChestRigItem.PLATE_SLOTS - 1) * PLATE_GAP;
        int plateX = INV_X + (INV_ROW_WIDTH - plateWidth) / 2;
        for (int index = 0; index < ChestRigItem.PLATE_SLOTS; index++) {
            this.addSlot(new ChestRigSlot(this.storage, index,
                    plateX + index * (SecureCaseLayout.STEP + PLATE_GAP), PLATE_Y));
        }

        // 储物分区从左上角依次排开，宽的分区排不下时自动换行；整体在 162 像素宽内居中。
        int[] offsetX = new int[this.compartments.size()];
        int[] offsetY = new int[this.compartments.size()];
        int cursorX = 0;
        int cursorY = 0;
        int rowHeight = 0;
        int totalWidth = 0;
        int totalHeight = 0;
        for (int index = 0; index < this.compartments.size(); index++) {
            Compartment compartment = this.compartments.get(index);
            int width = compartment.columns() * SecureCaseLayout.STEP;
            int height = compartment.rows() * SecureCaseLayout.STEP;
            if (cursorX > 0 && cursorX + width > INV_ROW_WIDTH) {
                cursorX = 0;
                cursorY += rowHeight + COMPARTMENT_GAP;
                rowHeight = 0;
            }
            offsetX[index] = cursorX;
            offsetY[index] = cursorY;
            cursorX += width + COMPARTMENT_GAP;
            rowHeight = Math.max(rowHeight, height);
            totalWidth = Math.max(totalWidth, cursorX - COMPARTMENT_GAP);
            totalHeight = Math.max(totalHeight, cursorY + height);
        }
        int gridLeft = INV_X + (INV_ROW_WIDTH - totalWidth) / 2;

        int slotIndex = 0;
        for (int index = 0; index < this.compartments.size(); index++) {
            Compartment compartment = this.compartments.get(index);
            for (int column = 0; column < compartment.columns(); column++) {
                for (int row = 0; row < compartment.rows(); row++) {
                    this.addSlot(new ChestRigSlot(this.storage,
                            ChestRigItem.STORAGE_START + slotIndex++,
                            gridLeft + offsetX[index] + column * SecureCaseLayout.STEP,
                            GRID_Y + offsetY[index] + row * SecureCaseLayout.STEP));
                }
            }
        }
        this.inventoryY = GRID_Y + totalHeight + 12;
        this.addStandardInventorySlots(inventory, INV_X, this.inventoryY);
    }

    public static void init() {
        menuType();
    }

    public static ExtendedMenuType<ChestRigMenu, RigData> menuType() {
        if (menuType == null) {
            menuType = Registry.register(BuiltInRegistries.MENU, ModRegistry.id("chest_rig"),
                    new ExtendedMenuType<ChestRigMenu, RigData>(ChestRigMenu::new, RigData.CODEC));
        }
        return menuType;
    }

    public int imageHeight() {
        return this.inventoryY + 58 + 18 + 8;
    }

    public int inventoryY() {
        return this.inventoryY;
    }

    public int slotCount() {
        return this.slotCount;
    }

    public static int plateLabelX() {
        return INV_X;
    }

    public static int plateLabelY() {
        return PLATE_Y + 5;
    }

    public static int storageLabelX() {
        return INV_X;
    }

    public static int storageLabelY() {
        return GRID_Y - 10;
    }

    public ChestRigStorage storage() {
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
        if (index < this.slotCount) {
            if (!this.moveItemStackTo(stack, this.slotCount, this.slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!this.moveItemStackTo(stack, 0, this.slotCount, false)) {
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
