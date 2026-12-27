package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 防弹胸挂界面里的槽位：前两个只收防弹插板，其余是胸挂自己的储物格。 */
public final class ChestRigSlot extends Slot {
    static final int STACK_LIMIT = 1;
    private final ChestRigStorage storage;

    public ChestRigSlot(ChestRigStorage storage, int slot, int x, int y) {
        super(storage, slot, x, y);
        this.storage = storage;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return this.storage.canPlaceItem(this.getContainerSlot(), stack);
    }

    @Override
    public int getMaxStackSize() {
        return STACK_LIMIT;
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return STACK_LIMIT;
    }
}
