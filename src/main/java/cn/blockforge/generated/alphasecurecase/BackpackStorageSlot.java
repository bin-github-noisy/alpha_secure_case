package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 背包内部的储物槽位，普通物品都能放（背包和安全箱除外）。 */
public final class BackpackStorageSlot extends Slot {
    private final BackpackStorage storage;

    public BackpackStorageSlot(BackpackStorage storage, int slot, int x, int y) {
        super(storage, slot, x, y);
        this.storage = storage;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return this.storage.canPlaceItem(this.getContainerSlot(), stack);
    }
}
