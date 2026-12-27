package cn.blockforge.generated.alphasecurecase.mixin;

import cn.blockforge.generated.alphasecurecase.BackpackContainer;
import cn.blockforge.generated.alphasecurecase.BackpackItem;
import cn.blockforge.generated.alphasecurecase.BackpackSlot;
import cn.blockforge.generated.alphasecurecase.ContainerMenuAccess;
import cn.blockforge.generated.alphasecurecase.SecureCaseContainer;
import cn.blockforge.generated.alphasecurecase.SecureCaseItem;
import cn.blockforge.generated.alphasecurecase.SecureCaseLayout;
import cn.blockforge.generated.alphasecurecase.SecureCaseMenu;
import cn.blockforge.generated.alphasecurecase.SecureCaseSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 在原版背包菜单里追加两个安装槽：紧挨盾牌槽右侧的安全箱槽（索引 46）
 * 和盾牌槽正上方的背包槽（索引 47）。
 * 安全箱内容格不再出现在背包界面，统一由按 B 键打开的安全箱界面管理；背包则按 N 键打开。
 */
@Mixin(InventoryMenu.class)
public abstract class InventoryMenuMixin implements SecureCaseMenu {
    @Unique
    private SecureCaseSlot secureSlot;
    @Unique
    private BackpackSlot backpackSlot;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void alphaSecureCase$addSlots(Inventory inventory, boolean active, Player player, CallbackInfo ci) {
        InventoryMenu self = (InventoryMenu) (Object) this;
        ContainerMenuAccess access = (ContainerMenuAccess) (Object) this;
        SecureCaseContainer caseContainer = new SecureCaseContainer(player);
        BackpackContainer backpackContainer = new BackpackContainer(player);

        // 两个槽都按盾牌槽的实际坐标推算，避免不同版本坐标变化
        int offhandX = 77;
        int offhandY = 62;
        for (Slot slot : self.slots) {
            if (slot.container == inventory && slot.getContainerSlot() == Inventory.SLOT_OFFHAND) {
                offhandX = slot.x;
                offhandY = slot.y;
                break;
            }
        }
        this.secureSlot = new SecureCaseSlot(caseContainer, 0, offhandX + 18, offhandY);
        access.alphaSecureCase$addSlot(this.secureSlot);
        this.backpackSlot = new BackpackSlot(backpackContainer, 0,
                offhandX, offhandY + SecureCaseLayout.BACKPACK_SLOT_OFFSET_Y);
        access.alphaSecureCase$addSlot(this.backpackSlot);
    }

    /** 从背包 Shift 点击安全箱或背包时，直接装进各自空着的槽位。 */
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void alphaSecureCase$quickMoveIntoSlot(Player player, int index,
                                                   CallbackInfoReturnable<ItemStack> cir) {
        InventoryMenu self = (InventoryMenu) (Object) this;
        if (index < InventoryMenu.INV_SLOT_START || index >= InventoryMenu.USE_ROW_SLOT_END) {
            return;
        }
        if (index >= self.slots.size()) {
            return;
        }
        Slot slot = self.slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) {
            return;
        }
        Slot target;
        if (stack.getItem() instanceof SecureCaseItem) {
            target = this.secureSlot;
        } else if (stack.getItem() instanceof BackpackItem) {
            target = this.backpackSlot;
        } else {
            return;
        }
        if (target == null || target.hasItem()) {
            return;
        }
        target.setByPlayer(stack.copy());
        slot.set(ItemStack.EMPTY);
        cir.setReturnValue(ItemStack.EMPTY);
    }

    @Override
    public Slot alphaSecureCase$getSecureSlot() {
        return this.secureSlot;
    }
}
