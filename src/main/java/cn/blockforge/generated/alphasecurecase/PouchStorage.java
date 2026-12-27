package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 针剂包内部的储物容器：内容保存在针剂包物品的 minecraft:container 组件里。
 * 容器只记住“针剂包在玩家背包的哪一格”，每次都从该格当前物品读写，
 * 这样界面打开期间服务端同步回来的新物品栈也不会被旧引用指丢。
 */
public final class PouchStorage implements Container {
    private final Inventory inventory;
    private final int inventorySlot;
    private final int size = InjectorPouchItem.SLOTS;

    private ItemStack lastSeenStack = ItemStack.EMPTY;
    private ItemContainerContents lastSeenContents = ItemContainerContents.EMPTY;
    private NonNullList<ItemStack> cache = NonNullList.withSize(this.size, ItemStack.EMPTY);

    public PouchStorage(Inventory inventory, int inventorySlot) {
        this.inventory = inventory;
        this.inventorySlot = inventorySlot;
    }

    /** 当前背包格里的针剂包；不是针剂包时返回空栈。 */
    public ItemStack pouchStack() {
        ItemStack stack = this.inventory.getItem(this.inventorySlot);
        return stack.getItem() instanceof InjectorPouchItem ? stack : ItemStack.EMPTY;
    }

    private static ItemContainerContents contentsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemContainerContents.EMPTY;
        }
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    /** 针剂包物品被服务端同步替换或内容被外部改动时，重新从组件读取缓存。 */
    private void syncFromPouch() {
        ItemStack stack = pouchStack();
        ItemContainerContents current = contentsOf(stack);
        if (stack == this.lastSeenStack && current.equals(this.lastSeenContents)) {
            return;
        }
        this.lastSeenStack = stack;
        this.lastSeenContents = current;
        NonNullList<ItemStack> reloaded = NonNullList.withSize(this.size, ItemStack.EMPTY);
        current.copyInto(reloaded);
        this.cache = reloaded;
    }

    private void writeBack() {
        ItemStack stack = pouchStack();
        if (stack.isEmpty()) {
            return;
        }
        ItemContainerContents contents = ItemContainerContents.fromItems(this.cache);
        if (contents.equals(ItemContainerContents.EMPTY)) {
            stack.remove(DataComponents.CONTAINER);
        } else {
            stack.set(DataComponents.CONTAINER, contents);
        }
        this.lastSeenStack = stack;
        this.lastSeenContents = contentsOf(stack);
    }

    @Override
    public int getContainerSize() {
        return this.size;
    }

    @Override
    public boolean isEmpty() {
        syncFromPouch();
        for (int i = 0; i < this.size; i++) {
            if (!this.cache.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        syncFromPouch();
        return slot >= 0 && slot < this.size ? this.cache.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        syncFromPouch();
        if (slot < 0 || slot >= this.size || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = this.cache.get(slot);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = stack.split(amount);
        if (stack.isEmpty()) {
            this.cache.set(slot, ItemStack.EMPTY);
        }
        setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        syncFromPouch();
        if (slot < 0 || slot >= this.size) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = this.cache.get(slot);
        this.cache.set(slot, ItemStack.EMPTY);
        setChanged();
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        syncFromPouch();
        if (slot < 0 || slot >= this.size) {
            return;
        }
        this.cache.set(slot, stack);
        setChanged();
    }

    @Override
    public void setChanged() {
        writeBack();
    }

    @Override
    public boolean stillValid(Player player) {
        return this.inventory.player == player && !pouchStack().isEmpty();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= this.size || !InjectorPouchItem.canStore(stack)) {
            return false;
        }
        syncFromPouch();
        return ItemNbtGuard.fits(pouchStack(), this.cache, slot, stack);
    }

    @Override
    public void clearContent() {
        syncFromPouch();
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
        setChanged();
    }
}
