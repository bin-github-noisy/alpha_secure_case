package cn.blockforge.generated.alphasecurecase;

import java.util.EnumSet;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.player.Player;

/**
 * 呼号电话召来的 UN 士兵的跟随 AI：主人走远了就小跑跟上，主人站着就守着。
 *
 * <p>只有身上没挂敌人目标时才跑（有敌人就交给 {@link ScavengerGunGoal} / 近战 AI 去打），
 * 免得跟随时把开枪的动作顶掉。</p>
 */
public class UnGuardGoal extends Goal {
    /** 离主人超过这个距离（格）才起步跟上。 */
    private static final double FOLLOW_START = 5.0;
    /** 跟到这个距离（格）以内就停下，别贴着主人乱转。 */
    private static final double FOLLOW_STOP = 2.5;

    private final UnSoldierEntity soldier;
    private final double speed;

    public UnGuardGoal(UnSoldierEntity soldier, double speed) {
        this.soldier = soldier;
        this.speed = speed;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        Player owner = this.soldier.guardOwner();
        if (owner == null || !this.soldier.isGuardingPlayer(owner) || this.hasEnemyTarget(owner)) {
            return false;
        }
        return this.soldier.distanceToSqr(owner) > FOLLOW_START * FOLLOW_START;
    }

    @Override
    public boolean canContinueToUse() {
        Player owner = this.soldier.guardOwner();
        if (owner == null || !this.soldier.isGuardingPlayer(owner) || this.hasEnemyTarget(owner)) {
            return false;
        }
        return this.soldier.distanceToSqr(owner) > FOLLOW_STOP * FOLLOW_STOP;
    }

    /** 身上是不是已经挂着活着的敌人（主人本身不算）。 */
    private boolean hasEnemyTarget(Player owner) {
        LivingEntity target = this.soldier.getTarget();
        return target != null && target.isAlive() && target != owner;
    }

    @Override
    public void tick() {
        Player owner = this.soldier.guardOwner();
        if (owner == null) {
            return;
        }
        this.soldier.getLookControl().setLookAt(owner, 30.0F, 30.0F);
        this.soldier.getNavigation().moveTo(owner, this.speed);
    }

    @Override
    public void stop() {
        this.soldier.getNavigation().stop();
    }
}
