package cn.blockforge.generated.alphasecurecase.mixin;

import cn.blockforge.generated.alphasecurecase.ContainerMenuAccess;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(AbstractContainerMenu.class)
public abstract class AbstractContainerMenuMixin implements ContainerMenuAccess {
    @Shadow
    protected abstract Slot addSlot(Slot slot);

    @Override
    public Slot alphaSecureCase$addSlot(Slot slot) {
        return this.addSlot(slot);
    }
}
