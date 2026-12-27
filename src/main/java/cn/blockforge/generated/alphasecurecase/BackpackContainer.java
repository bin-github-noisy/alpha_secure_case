package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 背包槽位背后的容器：直接读写玩家身上的背包物品。
 * path 是从身上背的背包往里走的格子索引路径（空表示身上背包本身），
 * 因此同一套代码既能管理身上背的背包，也能管理套在里面的第 2、3 层背包。
 */
public final class BackpackContainer implements Container {
    private final Player player;
    private final List<Integer> path;

    public BackpackContainer(Player player) {
        this(player, List.of());
    }

    public BackpackContainer(Player player, List<Integer> path) {
        this.player = player;
        this.path = List.copyOf(path);
    }

    /** 这个容器管理的是第几层背包：身上背的算第 1 层。 */
    public int layer() {
        return this.path.size() + 1;
    }

    /** 只有服务端才是数据的唯一写入方，客户端一律只读。 */
    public boolean isServerSide() {
        return !this.player.level().isClientSide();
    }

    public List<Integer> path() {
        return this.path;
    }

    /** 沿路径取到目标背包；路径断开或目标不是背包时返回空栈。 */
    public static ItemStack resolve(ItemStack root, List<Integer> path) {
        ItemStack current = root;
        for (int index : path) {
            if (!(current.getItem() instanceof BackpackItem backpack)) {
                return ItemStack.EMPTY;
            }
            NonNullList<ItemStack> slots = slotsOf(current, backpack);
            if (index < 0 || index >= slots.size()) {
                return ItemStack.EMPTY;
            }
            current = slots.get(index);
        }
        return current.getItem() instanceof BackpackItem ? current : ItemStack.EMPTY;
    }

    private static NonNullList<ItemStack> slotsOf(ItemStack stack, BackpackItem backpack) {
        NonNullList<ItemStack> slots = NonNullList.withSize(backpack.slots(), ItemStack.EMPTY);
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(slots);
        return slots;
    }

    /** 把路径最里层换成替换后的物品栈，再逐层写回外层背包的 container 组件。 */
    private static ItemStack replace(ItemStack current, List<Integer> path, int depth,
                                     UnaryOperator<ItemStack> operator) {
        if (depth == path.size()) {
            return operator.apply(current.copy());
        }
        if (!(current.getItem() instanceof BackpackItem backpack)) {
            return current;
        }
        NonNullList<ItemStack> slots = slotsOf(current, backpack);
        int index = path.get(depth);
        if (index < 0 || index >= slots.size()) {
            return current;
        }
        ItemStack child = replace(slots.get(index), path, depth + 1, operator);
        if (child == slots.get(index)) {
            return current;
        }
        slots.set(index, child);
        ItemStack updated = current.copy();
        writeContents(updated, ItemContainerContents.fromItems(slots));
        return updated;
    }

    private static void writeContents(ItemStack stack, ItemContainerContents contents) {
        if (contents.equals(ItemContainerContents.EMPTY)) {
            stack.remove(DataComponents.CONTAINER);
        } else {
            stack.set(DataComponents.CONTAINER, contents);
        }
    }

    private ItemStack target() {
        return resolve(PlayerBackpackData.getBackpack(this.player), this.path);
    }

    /** 替换这一层的背包并同步回玩家身上（外层背包会重新同步给附近玩家）。 */
    private void replaceTarget(UnaryOperator<ItemStack> operator) {
        ItemStack root = PlayerBackpackData.getBackpack(this.player);
        if (!this.path.isEmpty() && !(root.getItem() instanceof BackpackItem)) {
            return;
        }
        ItemStack updated = replace(root, this.path, 0, operator);
        PlayerBackpackData.setBackpack(this.player, updated);
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return this.target().isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return this.target();
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = this.target();
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = stack.split(amount);
        this.replaceTarget(current -> stack.isEmpty() ? ItemStack.EMPTY : stack);
        this.setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = this.target();
        this.replaceTarget(current -> ItemStack.EMPTY);
        this.setChanged();
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        ItemStack value = stack == null ? ItemStack.EMPTY : stack;
        this.replaceTarget(current -> value);
        this.setChanged();
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        this.setItem(0, ItemStack.EMPTY);
    }
}
