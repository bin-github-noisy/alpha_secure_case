package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.PlayerBackpackData;
import cn.blockforge.generated.alphasecurecase.PlayerBadgeData;
import cn.blockforge.generated.alphasecurecase.UnHelmetItem;
import cn.blockforge.generated.alphasecurecase.UnMissionBadgeItem;
import cn.blockforge.generated.alphasecurecase.client.BackpackRenderStateAccess;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 每帧提取渲染状态时，把玩家背包槽里的背包和胸甲槽里的防弹胸挂分别解析成物品模型渲染状态，
 * 供 BackpackRenderLayer 画到角色背后、ChestRigRenderLayer 穿到角色胸甲位置。
 *
 * <p>另外还要关掉原版的「默认头部物品」通道：头盔槽里的物品只要带 Equippable 又没有盔甲素材
 * （{@code HumanoidArmorLayer.shouldRender} 返回 false，UN 头盔就是这种），
 * 原版就会把它当成南瓜头那样的头部物品填进 {@code headItem}，由 CustomHeadLayer
 * 按头部方块缩放后画在头顶；本模组的 UnHelmetRenderLayer / UnHelmetLayer 又按佩戴变换画一遍，
 * 两顶位置不一样，看上去就是头上叠了两个头盔。所以这里把 headItem 清空，只留模组这一顶。</p>
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
    @Shadow
    protected ItemModelResolver itemModelResolver;

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void alphaSecureCase$extractBackpack(LivingEntity entity, LivingEntityRenderState renderState,
                                                 float partialTick, CallbackInfo ci) {
        // 这一半对所有生物生效：UN 士兵出生就戴着头盔，同样会被原版多画一顶。
        ItemStack wornHead = entity.getItemBySlot(EquipmentSlot.HEAD);
        if (wornHead.getItem() instanceof UnHelmetItem) {
            renderState.headItem.clear();
        }
        if (!(entity instanceof Player player) || !(renderState instanceof BackpackRenderStateAccess access)) {
            return;
        }
        ItemStackRenderState itemState = access.alphaSecureCase$getBackpackRenderState();
        ItemStack backpack = PlayerBackpackData.getBackpack(player);
        access.alphaSecureCase$setBackpackItem(backpack.getItem());
        if (backpack.isEmpty()) {
            itemState.clear();
        } else {
            // NONE 不做手持/物品栏姿态变换，直接保留模型本身的原点与朝向
            this.itemModelResolver.updateForLiving(itemState, backpack, ItemDisplayContext.NONE, player);
        }

        ItemStackRenderState rigState = access.alphaSecureCase$getChestRigRenderState();
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        if (chest.getItem() instanceof ChestRigItem) {
            access.alphaSecureCase$setChestRigItem(chest.getItem());
            this.itemModelResolver.updateForLiving(rigState, chest, ItemDisplayContext.NONE, player);
        } else {
            access.alphaSecureCase$setChestRigItem(null);
            rigState.clear();
        }

        ItemStackRenderState helmetState = access.alphaSecureCase$getHelmetRenderState();
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.getItem() instanceof UnHelmetItem) {
            access.alphaSecureCase$setHelmetItem(head.getItem());
            this.itemModelResolver.updateForLiving(helmetState, head, ItemDisplayContext.NONE, player);
        } else {
            access.alphaSecureCase$setHelmetItem(null);
            helmetState.clear();
        }

        // 脖子上挂着的 UN 特派团身份牌：存在玩家附件里，不在任何装备槽
        ItemStackRenderState badgeState = access.alphaSecureCase$getBadgeRenderState();
        ItemStack badge = PlayerBadgeData.getBadge(player);
        if (badge.getItem() instanceof UnMissionBadgeItem) {
            access.alphaSecureCase$setBadgeItem(badge.getItem());
            this.itemModelResolver.updateForLiving(badgeState, badge, ItemDisplayContext.NONE, player);
        } else {
            access.alphaSecureCase$setBadgeItem(null);
            badgeState.clear();
        }
    }
}
