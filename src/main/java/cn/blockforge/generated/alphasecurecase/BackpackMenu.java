package cn.blockforge.generated.alphasecurecase;

import cn.blockforge.generated.alphasecurecase.BackpackItem.Compartment;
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
 * 按 N 键打开的背包界面：储物分区按行排布在玩家物品栏上方，较高的背包在左侧并排显示。
 * 1×1 副袋排成主仓右侧的一列；多个矩形分区之间留出间隔，宽分区排不下时自动换行。
 * 背包可以套包（最多 3 层），path 记录从身上背的背包往里走到当前这只背包的格子索引。
 */
public final class BackpackMenu extends AbstractContainerMenu {
    public static final int IMAGE_WIDTH = 176;
    public static final int INV_X = 8;
    public static final int GRID_Y = 20;
    public static final int INV_ROW_WIDTH = 162;
    /** 多个储物分区之间留出的间隔（像素）。 */
    public static final int COMPARTMENT_GAP = 4;
    /** 1×1 副袋列与主仓之间留出的间隔（像素）。 */
    public static final int POUCH_GAP = 10;

    /**
     * 服务端打开界面时把当前背包的各储物分区尺寸以及套包路径同步给客户端，
     * 保证两端槽位布局和层级一致。
     */
    public record BackpackData(List<Compartment> compartments, List<Integer> path) {
        public BackpackData {
            if (compartments == null || compartments.isEmpty()) {
                compartments = List.of(new Compartment(1, 1));
            }
            compartments = List.copyOf(compartments);
            path = List.copyOf(path);
        }

        public BackpackData(int columns, int rows, List<Integer> path) {
            this(List.of(new Compartment(columns, rows)), path);
        }

        public BackpackData(int columns, int rows) {
            this(columns, rows, List.of());
        }

        public int slotCount() {
            int total = 0;
            for (Compartment compartment : this.compartments) {
                total += compartment.slots();
            }
            return total;
        }

        /** 这只是第几层背包：身上背的算第 1 层。 */
        public int layer() {
            return this.path.size() + 1;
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

        private static BackpackData fromFlat(List<Integer> flat, List<Integer> path) {
            List<Compartment> restored = new ArrayList<>();
            for (int i = 0; i + 1 < flat.size(); i += 2) {
                restored.add(new Compartment(flat.get(i), flat.get(i + 1)));
            }
            return new BackpackData(restored, path);
        }

        public static final StreamCodec<RegistryFriendlyByteBuf, BackpackData> CODEC = StreamCodec.composite(
                ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.VAR_INT), BackpackData::flatCompartments,
                ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.VAR_INT), BackpackData::path,
                BackpackData::fromFlat);
    }

    private static ExtendedMenuType<BackpackMenu, BackpackData> menuType;

    private final Inventory inventory;
    private final BackpackStorage storage;
    private final List<Compartment> compartments;
    private final int slotCount;
    private final List<Integer> path;
    private final boolean sideBySide;
    private final int gridLeft;
    private final int gridHeight;
    private final int inventoryX;
    private final int inventoryY;

    public BackpackMenu(int syncId, Inventory inventory, BackpackData data) {
        super(menuType(), syncId);
        this.inventory = inventory;
        this.compartments = data.compartments();
        this.path = data.path();
        this.slotCount = data.slotCount();
        this.storage = new BackpackStorage(
                new BackpackContainer(inventory.player, this.path), this.slotCount);

        // 先算每个分区在界面里的相对位置：1×1 副袋排在右侧一列，其余分区从左上角依次排开。
        int[] offsetX = new int[this.compartments.size()];
        int[] offsetY = new int[this.compartments.size()];
        List<Integer> pouches = new ArrayList<>();
        int cursorX = 0;
        int cursorY = 0;
        int rowHeight = 0;
        int mainWidth = 0;
        int mainHeight = 0;
        boolean placed = false;
        for (int index = 0; index < this.compartments.size(); index++) {
            Compartment compartment = this.compartments.get(index);
            if (compartment.pouch()) {
                pouches.add(index);
                continue;
            }
            int width = compartment.columns() * SecureCaseLayout.STEP;
            int height = compartment.rows() * SecureCaseLayout.STEP;
            if (placed && cursorX > 0 && cursorX + width > INV_ROW_WIDTH) {
                cursorX = 0;
                cursorY += rowHeight + COMPARTMENT_GAP;
                rowHeight = 0;
            }
            offsetX[index] = cursorX;
            offsetY[index] = cursorY;
            cursorX += width + COMPARTMENT_GAP;
            rowHeight = Math.max(rowHeight, height);
            mainWidth = Math.max(mainWidth, cursorX - COMPARTMENT_GAP);
            mainHeight = Math.max(mainHeight, cursorY + height);
            placed = true;
        }
        int pouchX = mainWidth + (pouches.isEmpty() ? 0 : POUCH_GAP);
        int pouchY = Math.max(0, (mainHeight - pouches.size() * SecureCaseLayout.STEP) / 2);
        for (int i = 0; i < pouches.size(); i++) {
            offsetX[pouches.get(i)] = pouchX;
            offsetY[pouches.get(i)] = pouchY + i * SecureCaseLayout.STEP;
        }
        int totalWidth = mainWidth
                + (pouches.isEmpty() ? 0 : POUCH_GAP + SecureCaseLayout.STEP);
        int totalHeight = Math.max(mainHeight, pouches.size() * SecureCaseLayout.STEP);
        this.gridHeight = totalHeight;
        Compartment main = this.mainCompartment();
        this.sideBySide = main.rows() > 4;
        this.gridLeft = this.sideBySide ? INV_X : INV_X + (INV_ROW_WIDTH - totalWidth) / 2;

        int slotIndex = 0;
        for (int index = 0; index < this.compartments.size(); index++) {
            Compartment compartment = this.compartments.get(index);
            for (int column = 0; column < compartment.columns(); column++) {
                for (int row = 0; row < compartment.rows(); row++) {
                    this.addSlot(new BackpackStorageSlot(this.storage, slotIndex++,
                            this.gridLeft + offsetX[index] + column * SecureCaseLayout.STEP,
                            GRID_Y + offsetY[index] + row * SecureCaseLayout.STEP));
                }
            }
        }
        this.inventoryX = this.sideBySide
                ? INV_X + totalWidth + (pouches.isEmpty() ? 20 : POUCH_GAP)
                : INV_X;
        this.inventoryY = this.sideBySide
                ? GRID_Y + (mainHeight - 76) / 2
                : GRID_Y + totalHeight + 12;
        this.addStandardInventorySlots(inventory, this.inventoryX, this.inventoryY);
    }

    /** 在公共初始化阶段调用，注册背包界面菜单类型。 */
    public static void init() {
        menuType();
    }

    public static ExtendedMenuType<BackpackMenu, BackpackData> menuType() {
        if (menuType == null) {
            menuType = Registry.register(BuiltInRegistries.MENU, ModRegistry.id("backpack"),
                    new ExtendedMenuType<BackpackMenu, BackpackData>(BackpackMenu::new, BackpackData.CODEC));
        }
        return menuType;
    }

    /** 主仓：第一个不是 1×1 副袋的分区，没有则退回第一个分区。 */
    private Compartment mainCompartment() {
        for (Compartment compartment : this.compartments) {
            if (!compartment.pouch()) {
                return compartment;
            }
        }
        return this.compartments.get(0);
    }

    public int inventoryX() {
        return this.inventoryX;
    }

    public int inventoryY() {
        return this.inventoryY;
    }

    public int imageWidth() {
        return this.sideBySide ? this.inventoryX + IMAGE_WIDTH - INV_X : IMAGE_WIDTH;
    }

    public int imageHeight() {
        return Math.max(GRID_Y + this.gridHeight, this.inventoryY + 76) + 8;
    }

    public int slotCount() {
        return this.slotCount;
    }

    public BackpackStorage storage() {
        return this.storage;
    }

    /** 从身上背的背包往里的格子索引路径，空表示当前就是身上背的背包。 */
    public List<Integer> path() {
        return this.path;
    }

    /** 当前界面是第几层背包：身上背的算第 1 层。 */
    public int layer() {
        return this.path.size() + 1;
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
