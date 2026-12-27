package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.SlotPositionAccess;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

/** Slot 的 x / y 是 final 字段，创造模式物品栏重排槽位时需要通过 mixin 调整。 */
@Mixin(Slot.class)
public abstract class SlotPositionMixin implements SlotPositionAccess {
    @Shadow
    @Final
    @Mutable
    public int x;

    @Shadow
    @Final
    @Mutable
    public int y;

    @Override
    public void alphaSecureCase$setSlotPosition(int x, int y) {
        this.x = x;
        this.y = y;
    }
}
