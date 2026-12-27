package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 针剂包内部储物槽位，只接受带药水效果的物品或武器。 */
public final class PouchStorageSlot extends Slot {
    private final PouchStorage storage;

    public PouchStorageSlot(PouchStorage storage, int slot, int x, int y) {
        super(storage, slot, x, y);
        this.storage = storage;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return this.storage.canPlaceItem(this.getContainerSlot(), stack);
    }
}
