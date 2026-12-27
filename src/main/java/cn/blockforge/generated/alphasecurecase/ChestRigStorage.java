package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 穿在身上的防弹胸挂内部的容器：直接读写玩家胸甲槽里那件胸挂物品的 minecraft:container 组件。
 * 前 2 格是防弹插板槽（只收插板），后面是胸挂自己的储物格：
 * TV-115B 为 3×3，FCPC V6 为 3×2 + 4×2，6B45 通用为 4×4，总格数由胸挂物品的分区决定。
 * 写法跟 BackpackStorage 一致：两端都写，服务端是唯一真数据，客户端写的是本地预测镜像。
 */
public final class ChestRigStorage implements Container {
    private static final Logger LOGGER = LoggerFactory.getLogger(ChestRigStorage.class);

    private final Player player;
    private final int size;

    private ItemStack lastSeenRig = ItemStack.EMPTY;
    private ItemContainerContents lastSeenContents = ItemContainerContents.EMPTY;
    private NonNullList<ItemStack> cache;

    public ChestRigStorage(Player player, int size) {
        this.player = player;
        this.size = Math.max(ChestRigItem.PLATE_SLOTS, size);
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
    }

    /** 当前胸甲槽里的胸挂；不是胸挂时返回空栈。 */
    public ItemStack rigStack() {
        ItemStack stack = this.player.getItemBySlot(EquipmentSlot.CHEST);
        return stack.getItem() instanceof ChestRigItem ? stack : ItemStack.EMPTY;
    }

    private static ItemContainerContents contentsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemContainerContents.EMPTY;
        }
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    private void syncFromRig() {
        ItemStack rig = this.rigStack();
        ItemContainerContents current = contentsOf(rig);
        if (ItemStack.isSameItemSameComponents(rig, this.lastSeenRig)
                && current.equals(this.lastSeenContents)) {
            return;
        }
        this.lastSeenRig = rig;
        this.lastSeenContents = current;
        NonNullList<ItemStack> reloaded = NonNullList.withSize(this.size, ItemStack.EMPTY);
        current.copyInto(reloaded);
        this.cache = reloaded;
    }

    private void writeBack() {
        ItemStack rig = this.rigStack();
        if (!(rig.getItem() instanceof ChestRigItem item) || item.totalSlots() != this.size) {
            if (!this.player.level().isClientSide()) {
                LOGGER.warn("Chest rig write refused: chest slot item is not a matching chest rig ({}, size {})",
                        rig.getItem(), this.size);
            }
            return;
        }
        ItemStack updated = rig.copy();
        ChestRigItem.writeSlots(updated, this.cache);
        this.player.setItemSlot(EquipmentSlot.CHEST, updated);
        this.lastSeenRig = updated;
        this.lastSeenContents = contentsOf(updated);
    }

    public boolean isInstalled() {
        ItemStack rig = this.rigStack();
        return rig.getItem() instanceof ChestRigItem item && item.totalSlots() == this.size;
    }

    @Override
    public int getContainerSize() {
        return this.size;
    }

    @Override
    public boolean isEmpty() {
        syncFromRig();
        for (int index = 0; index < this.size; index++) {
            if (!this.cache.get(index).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        syncFromRig();
        return slot >= 0 && slot < this.size ? this.cache.get(slot) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        syncFromRig();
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
        syncFromRig();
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
        syncFromRig();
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
        return isInstalled();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= this.size || stack.isEmpty()) {
            return false;
        }
        if (slot < ChestRigItem.PLATE_SLOTS) {
            return stack.getItem() instanceof BallisticPlateItem;
        }
        // 胸挂不能再塞进胸挂：两件胸挂互套会让物品 NBT 无限膨胀，最终撑爆客户端的接收上限
        if (stack.getItem() instanceof ChestRigItem || stack.getItem() instanceof InjectorPouchItem) {
            return false;
        }
        if (!BackpackItem.canStore(stack, 1)) {
            return false;
        }
        syncFromRig();
        return ItemNbtGuard.fits(rigStack(), this.cache, slot, stack);
    }

    @Override
    public void clearContent() {
        syncFromRig();
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
        setChanged();
    }
}
