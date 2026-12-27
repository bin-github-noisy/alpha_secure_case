package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** 安全箱内部的储物槽位，只在装上了对应尺寸的安全箱时可用。 */
public final class SecureCaseStorageSlot extends Slot {
    private final SecureCaseStorage storage;
    private final boolean alwaysActive;

    public SecureCaseStorageSlot(SecureCaseStorage storage, int slot, int x, int y) {
        this(storage, slot, x, y, false);
    }

    /**
     * alwaysActive 用于独立的安全箱界面：界面尺寸由服务端发来的安全箱尺寸决定，
     * 已经只包含可用槽位，不需要再依赖客户端同步到的安全箱数据，避免同步延迟时格子被锁住。
     */
    public SecureCaseStorageSlot(SecureCaseStorage storage, int slot, int x, int y, boolean alwaysActive) {
        super(storage, slot, x, y);
        this.storage = storage;
        this.alwaysActive = alwaysActive;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return this.storage.canPlaceItem(getContainerSlot(), stack);
    }

    @Override
    public boolean mayPickup(Player player) {
        return this.alwaysActive || this.storage.isSlotActive(getContainerSlot());
    }

    @Override
    public boolean isActive() {
        return this.alwaysActive || this.storage.isSlotActive(getContainerSlot());
    }
}
