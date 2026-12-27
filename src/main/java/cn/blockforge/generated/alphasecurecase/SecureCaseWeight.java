package cn.blockforge.generated.alphasecurecase;

import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/**
 * 安全箱负重：按安装的安全箱重量给玩家挂一个移动速度修饰符。
 * 惩罚按所有安全箱里最重的那只归一化，最重的 Kappa 刚好 -12% 移速。
 * 修饰符是临时的，每 tick 根据当前安装的安全箱校正一次，卸下或换轻箱就会恢复。
 */
public final class SecureCaseWeight {
    private static final Identifier MODIFIER_ID = ModRegistry.id("secure_case_weight");

    private SecureCaseWeight() {
    }

    /** 按玩家当前安装的安全箱同步移动速度修饰符；客户端与服务端都调用，保证本地预测一致。 */
    public static void apply(Player player) {
        if (player == null) {
            return;
        }
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        SecureCaseDefinition definition = PlayerSecureCaseData.getInstalledDefinition(player);
        double penalty = definition == null ? 0.0 : definition.speedPenalty();
        AttributeModifier existing = speed.getModifier(MODIFIER_ID);
        if (penalty <= 0.0) {
            if (existing != null) {
                speed.removeModifier(MODIFIER_ID);
            }
            return;
        }
        if (existing != null
                && existing.operation() == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL
                && Math.abs(existing.amount() + penalty) < 1e-6) {
            return;
        }
        speed.addOrUpdateTransientModifier(new AttributeModifier(
                MODIFIER_ID, -penalty, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }
}
