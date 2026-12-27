package cn.blockforge.generated.alphasecurecase.mixin;

import cn.blockforge.generated.alphasecurecase.UnMissionBadgeItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 戴着 UN 特派团身份牌的玩家是村庄的友好方：铁傀儡不把它当攻击目标。
 * 原版铁傀儡选玩家目标时走 {@code NeutralMob.isAngryAt}，那里第一步就是问 {@code canAttack}，
 * 这里挡掉之后既不会主动盯上，也不会因为村庄声望被惹毛而追着打。
 */
@Mixin(IronGolem.class)
public abstract class IronGolemMixin {
    @Inject(method = "canAttack(Lnet/minecraft/world/entity/LivingEntity;)Z", at = @At("HEAD"),
            cancellable = true)
    private void alphaSecureCase$ignoreBadgeWearer(LivingEntity target, CallbackInfoReturnable<Boolean> cir) {
        if (UnMissionBadgeItem.isWorn(target)) {
            cir.setReturnValue(false);
        }
    }
}
