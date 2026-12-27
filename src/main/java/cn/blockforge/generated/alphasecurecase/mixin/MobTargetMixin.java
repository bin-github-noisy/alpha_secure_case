package cn.blockforge.generated.alphasecurecase.mixin;

import cn.blockforge.generated.alphasecurecase.UnMissionBadgeItem;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.golem.IronGolem;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 铁傀儡的目标即使绕过 {@code canAttack}（比如 DefendVillageTargetGoal 直接指派），
 * 也不能落到戴着 UN 特派团身份牌的玩家头上：这里在 {@code Mob.setTarget} 入口挡掉。
 * 只对铁傀儡生效，其他生物的目标行为一点不变。
 */
@Mixin(Mob.class)
public abstract class MobTargetMixin {
    @Inject(method = "setTarget(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At("HEAD"),
            cancellable = true)
    private void alphaSecureCase$ignoreBadgeWearer(LivingEntity target, CallbackInfo ci) {
        if ((Object) this instanceof IronGolem && UnMissionBadgeItem.isWorn(target)) {
            ci.cancel();
        }
    }
}
