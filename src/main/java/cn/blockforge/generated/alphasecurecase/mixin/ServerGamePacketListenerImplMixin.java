package cn.blockforge.generated.alphasecurecase.mixin;

import cn.blockforge.generated.alphasecurecase.BackpackSlot;
import cn.blockforge.generated.alphasecurecase.InstalledItemSync;
import cn.blockforge.generated.alphasecurecase.SecureCaseSlot;
import net.minecraft.network.protocol.PacketUtils;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 创造模式下客户端是通过 ServerboundSetCreativeModeSlotPacket 同步背包槽位改动的，
 * 原版只处理 1..45 号槽位。追加的安全箱安装槽（索引 46）和背包槽（索引 47）不在这个范围里，
 * 换上去的安全箱 / 背包因此永远到不了服务端，服务端一直停在最初装的那个。
 * 这里补上对这两个槽位的处理，让创造模式下的更换也能正常同步。
 *
 * 注意：这两个槽位装的是「装着东西的容器」，箱内 / 包内物品由服务端单方面维护，客户端那份只是镜像。
 * 客户端镜像一旦和服务端走岔（本地预测、或副本滞后），回推过来就会把服务端的内容冲掉、
 * 或者在客户端留下一份服务端根本没有的东西 —— 切到生存模式就表现为拿不出来的假物品。
 * 所以这里处理完必定整份重推一次服务端的真实内容，让两边随时对齐。
 */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class ServerGamePacketListenerImplMixin {
    @Shadow
    public ServerPlayer player;

    @Inject(method = "handleSetCreativeModeSlot", at = @At("HEAD"), cancellable = true)
    private void alphaSecureCase$handleCreativeSecureSlot(ServerboundSetCreativeModeSlotPacket packet,
                                                          CallbackInfo ci) {
        ServerPlayer player = this.player;
        PacketUtils.ensureRunningOnSameThread(packet, (ServerGamePacketListenerImpl) (Object) this, player.level());
        if (!player.hasInfiniteMaterials()) {
            return;
        }
        int slotIndex = packet.slotNum();
        if (slotIndex < 0 || slotIndex >= player.inventoryMenu.slots.size()) {
            return;
        }
        Slot slot = player.inventoryMenu.getSlot(slotIndex);
        if (!(slot instanceof SecureCaseSlot) && !(slot instanceof BackpackSlot)) {
            return;
        }

        ItemStack stack = packet.itemStack();
        boolean valid = stack.isItemEnabled(player.level().enabledFeatures())
                && (stack.isEmpty() || (stack.getCount() <= stack.getMaxStackSize() && slot.mayPlace(stack)));
        // 同一个物品回推：多半是客户端那份滞后 / 本地预测出来的镜像（包内内容已经不作数了），
        // 直接收下的话服务端箱内 / 包内物品会被冲掉，客户端却还照样显示 —— 切生存就是假物品。
        // 换一只不同型号的、或从槽里取下来（空手），照常接受。
        if (valid && !alphaSecureCase$replacesInstalledItem(slot.getItem(), stack)) {
            slot.setByPlayer(stack);
        }
        // 处理完整份重推一次服务端真实内容，把客户端的预测结果拉回与服务端一致
        InstalledItemSync.pushToClient(player);
        ci.cancel();
    }

    /** 服务端槽位里已经装着同一件物品时，客户端推回来的那份同物品副本不作数。 */
    private static boolean alphaSecureCase$replacesInstalledItem(ItemStack installed, ItemStack incoming) {
        return !installed.isEmpty() && !incoming.isEmpty() && ItemStack.isSameItem(installed, incoming);
    }

    /**
     * 每次点击处理完，都把服务端真正装备着的安全箱 / 背包整份重推一次给客户端。
     * 这两个槽位里装的是「装着东西的容器」，包内 / 箱内物品由服务端单方面维护；客户端为了手感
     * 会先做本地预测，一旦服务端没有认这次操作（原版这里只按客户端上报的状态做差分补发，
     * 双份一致时什么都不发），本地那份就会一直留着 —— 就是「看着在、拿不出来」的假物品，
     * 切到生存模式还会挡住正常读写。这里主动补一发，保证两边每次交互后都对齐。
     */
    @Inject(method = "handleContainerClick", at = @At("RETURN"))
    private void alphaSecureCase$reassertInstalled(ServerboundContainerClickPacket packet, CallbackInfo ci) {
        InstalledItemSync.pushToClient(this.player);
        // 界面内的储物格同理：客户端上报的只是它「预测」出来的状态，服务端照这份差分后
        // 就可能认为无需补发。客户端本地镜像一旦把这条预测冲掉，东西就凭空消失了。
        // 这里强制把本模组装包界面的储物格标脏再广播一次，让界面内容始终等于服务端真实内容。
        InstalledItemSync.pushStorageSlots(this.player.containerMenu);
    }

    /** 关界面时再对齐一次：界面内的预测残留不该带进正常物品栏操作里。 */
    @Inject(method = "handleContainerClose", at = @At("RETURN"))
    private void alphaSecureCase$reassertOnClose(ServerboundContainerClosePacket packet, CallbackInfo ci) {
        InstalledItemSync.pushToClient(this.player);
    }
}
