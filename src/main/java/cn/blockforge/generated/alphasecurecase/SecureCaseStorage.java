package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 安全箱内部的储物容器：内容保存在安全箱物品的 minecraft:container 组件里，
 * 因此安全箱被取下、放下或随玩家死亡保留时，箱内物品都跟着走。
 * 槽位网格固定为所有安全箱里最大的尺寸，实际可用区域跟随当前安装的安全箱数据。
 */
public final class SecureCaseStorage implements Container {
    private final SecureCaseContainer caseContainer;
    private final int gridHeight;
    private final int size;

    private ItemStack lastSeenCaseStack = ItemStack.EMPTY;
    private ItemContainerContents lastSeenContents = ItemContainerContents.EMPTY;
    private NonNullList<ItemStack> cache;

    public SecureCaseStorage(SecureCaseContainer caseContainer, int gridWidth, int gridHeight) {
        this.caseContainer = caseContainer;
        this.gridHeight = gridHeight;
        this.size = gridWidth * gridHeight;
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
    }

    private static ItemContainerContents contentsOf(ItemStack stack) {
        if (stack.isEmpty()) {
            return ItemContainerContents.EMPTY;
        }
        return stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
    }

    /** 安全箱物品被替换或内容被外部改动时，重新从物品组件读取缓存。 */
    private void syncFromCase() {
        ItemStack caseStack = caseContainer.getItem(0);
        ItemContainerContents current = contentsOf(caseStack);
        if (caseStack == this.lastSeenCaseStack && current.equals(this.lastSeenContents)) {
            return;
        }
        this.lastSeenCaseStack = caseStack;
        this.lastSeenContents = current;
        NonNullList<ItemStack> reloaded = NonNullList.withSize(this.size, ItemStack.EMPTY);
        current.copyInto(reloaded);
        this.cache = reloaded;
    }

    private void writeBack() {
        // 两端都写：服务端写真数据，客户端只写本地镜像（客户端的附件写入不会回传服务端）。
        // 客户端必须跟着本地预测一起写，否则镜像和界面缓存对不上，下一次从镜像重载缓存时
        // 刚放进去的东西会被旧镜像冲掉 —— 表现就是"东西根本放不进去"。
        // 假物品改由服务端每次交互后重推已装备容器的真实内容来兜底（见 InstalledItemSync）。
        ItemStack caseStack = caseContainer.getItem(0);
        if (!(caseStack.getItem() instanceof SecureCaseItem)) {
            return;
        }
        ItemContainerContents contents = ItemContainerContents.fromItems(this.cache);
        if (contents.equals(ItemContainerContents.EMPTY)) {
            caseStack.remove(DataComponents.CONTAINER);
        } else {
            caseStack.set(DataComponents.CONTAINER, contents);
        }
        // 就地改组件不会触发附件同步，这里重新塞回容器，让服务端把最新内容推给客户端
        this.caseContainer.setItem(0, caseStack);
        this.lastSeenCaseStack = caseStack;
        this.lastSeenContents = contentsOf(caseStack);
    }

    public SecureCaseDefinition getInstalledDefinition() {
        ItemStack caseStack = this.caseContainer.getItem(0);
        return caseStack.getItem() instanceof SecureCaseItem item ? item.definition() : null;
    }

    public boolean isUnlocked() {
        return this.getInstalledDefinition() != null;
    }

    public boolean isSlotActive(int slot) {
        if (slot < 0 || slot >= this.size) {
            return false;
        }
        SecureCaseDefinition definition = this.getInstalledDefinition();
        if (definition == null) {
            return false;
        }
        int column = slot / this.gridHeight;
        int row = slot % this.gridHeight;
        return definition.cellActive(column, row);
    }

    @Override
    public int getContainerSize() {
        return this.size;
    }

    @Override
    public boolean isEmpty() {
        syncFromCase();
        for (int i = 0; i < this.size; i++) {
            if (!this.cache.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        syncFromCase();
        return this.cache.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        syncFromCase();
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
        syncFromCase();
        ItemStack stack = this.cache.get(slot);
        this.cache.set(slot, ItemStack.EMPTY);
        setChanged();
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        syncFromCase();
        this.cache.set(slot, stack);
        setChanged();
    }

    @Override
    public void setChanged() {
        writeBack();
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        // 安全箱不能套娃；背包也不让塞进安全箱，免得包里的东西蹭到安全箱的死亡保护
        if (!this.isSlotActive(slot) || stack.isEmpty()
                || stack.getItem() instanceof SecureCaseItem
                || stack.getItem() instanceof BackpackItem) {
            return false;
        }
        syncFromCase();
        return ItemNbtGuard.fits(this.caseContainer.getItem(0), this.cache, slot, stack);
    }

    @Override
    public void clearContent() {
        syncFromCase();
        this.cache = NonNullList.withSize(this.size, ItemStack.EMPTY);
        setChanged();
    }
}
