package cn.blockforge.generated.alphasecurecase.mixin.client;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取创造模式物品栏包装槽位（SlotWrapper）里被包装的原始槽位。 */
@Mixin(targets = "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen$SlotWrapper")
public interface SlotWrapperAccess {
    @Accessor("target")
    Slot alphaSecureCase$target();
}
