package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 背包内部的储物容器：内容保存在背包物品的 minecraft:container 组件里，
 * 因此背包被取下、放进箱子或随玩家死亡掉落时，包内物品都跟着走。
 * 写法参考 SecureCaseStorage，格子数由当前背包尺寸决定（3×3、4×3 或 3×4+2 副袋）。
 * 这只存储既可能属于身上背的背包（第 1 层），也可能属于套在里面的第 2、3 层背包，
 * 层数由 BackpackContainer.layer() 给出，用来限制再往里放的背包不能超过 3 层。
 */
public final class BackpackStorage implements Container {
    private static final Logger LOGGER = LoggerFactory.getLogger(BackpackStorage.class);

    private final BackpackContainer backpackContainer;
    private final int size;

    private ItemStack lastSeenBackpackStack = ItemStack.EMPTY;
    private ItemContainerContents lastSeenContents = ItemContainerContents.EMPTY;
    private NonNullList<ItemStack> cache;

    public BackpackStorage(BackpackContainer backpackContainer, int size) {
        this.backpackContainer = backpackContainer;
        this.size = Math.max(1, size);
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
    }

    private static ItemContainerContents contentsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemContainerContents.EMPTY;
        }
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    /** 背包物品被替换或内容被外部改动时，重新从物品组件读取缓存。 */
    private void syncFromBackpack() {
        ItemStack backpackStack = this.backpackContainer.getItem(0);
        ItemContainerContents current = contentsOf(backpackStack);
        if (ItemStack.isSameItemSameComponents(backpackStack, this.lastSeenBackpackStack)
                && current.equals(this.lastSeenContents)) {
            return;
        }
        this.lastSeenBackpackStack = backpackStack;
        this.lastSeenContents = current;
        NonNullList<ItemStack> reloaded = NonNullList.withSize(this.size, ItemStack.EMPTY);
        current.copyInto(reloaded);
        this.cache = reloaded;
    }

    private void writeBack() {
        // 两端都要写：服务端写的是真数据，客户端写的只是本地那份镜像（附件同步是单向的，
        // 客户端的 setAttached 不会回传服务端，所以不可能污染服务端数据）。
        // 客户端必须跟着预测一起写，否则本地缓存和镜像对不上，下一次 syncFromBackpack()
        // 读镜像时刚放进去的东西就被旧镜像冲掉了 —— 表现就是"生存模式根本放不进去"。
        // 假物品的问题改由服务端在每次交互后重推已装备容器的真实内容来兜底（见 InstalledItemSync）。
        ItemStack backpackStack = this.backpackContainer.getItem(0);
        if (!(backpackStack.getItem() instanceof BackpackItem)) {
            if (this.backpackContainer.isServerSide()) {
                LOGGER.warn("Backpack write refused: worn item is not a backpack ({}), slot data lost",
                        backpackStack.getItem());
            }
            return;
        }
        ItemStack updated = backpackStack.copy();
        ItemContainerContents contents = ItemContainerContents.fromItems(this.cache);
        if (contents.equals(ItemContainerContents.EMPTY)) {
            updated.remove(DataComponents.CONTAINER);
        } else {
            updated.set(DataComponents.CONTAINER, contents);
        }
        this.backpackContainer.setItem(0, updated);
        this.lastSeenBackpackStack = updated;
        this.lastSeenContents = contentsOf(updated);
    }

    public boolean isInstalled() {
        ItemStack stack = this.backpackContainer.getItem(0);
        return stack.getItem() instanceof BackpackItem backpack && backpack.slots() == this.size;
    }

    @Override
    public int getContainerSize() {
        return this.size;
    }

    @Override
    public boolean isEmpty() {
        syncFromBackpack();
        for (int i = 0; i < this.size; i++) {
            if (!this.cache.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        syncFromBackpack();
        return slot >= 0 && slot < this.size ? this.cache.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        syncFromBackpack();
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
        syncFromBackpack();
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
        syncFromBackpack();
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
        return this.isInstalled();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= this.size || stack.isEmpty()
                || !BackpackItem.canStore(stack, this.backpackContainer.layer())) {
            return false;
        }
        syncFromBackpack();
        return ItemNbtGuard.fits(this.backpackContainer.getItem(0), this.cache, slot, stack);
    }

    @Override
    public void clearContent() {
        syncFromBackpack();
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
        setChanged();
    }
}
