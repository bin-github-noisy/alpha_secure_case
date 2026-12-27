package cn.blockforge.generated.alphasecurecase;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * 进攻村庄的拾荒者 AI：{@link UnVillageGarrison} 刷出来扑村的那批拾荒者身上带着村庄中心，
 * 没敌人可打时一路往村子中心走；进了村子（离中心 6 格内）就让位给闲逛 AI。
 * 有敌人目标（玩家、UN 士兵、村民）时让位给射击 / 近战 AI，先打完再继续扑村。
 */
public class ScavengerSiegeGoal extends Goal {
    /** 离村子中心超过这个距离（格）才继续往村里走。 */
    private static final double MARCH_START = 12.0;
    /** 走到这个距离（格）以内就算进村了。 */
    private static final double MARCH_STOP = 6.0;

    private final ScavengerEntity scavenger;
    private final double speed;

    public ScavengerSiegeGoal(ScavengerEntity scavenger, double speed) {
        this.scavenger = scavenger;
        this.speed = speed;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        BlockPos center = this.scavenger.siegeCenter();
        if (center == null || this.hasEnemyTarget()) {
            return false;
        }
        return this.scavenger.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5,
                center.getZ() + 0.5) > MARCH_START * MARCH_START;
    }

    @Override
    public boolean canContinueToUse() {
        BlockPos center = this.scavenger.siegeCenter();
        if (center == null || this.hasEnemyTarget()) {
            return false;
        }
        return this.scavenger.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5,
                center.getZ() + 0.5) > MARCH_STOP * MARCH_STOP;
    }

    /** 身上是不是挂着活着的敌人目标。 */
    private boolean hasEnemyTarget() {
        var target = this.scavenger.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void tick() {
        BlockPos center = this.scavenger.siegeCenter();
        if (center == null) {
            return;
        }
        this.scavenger.getNavigation().moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, this.speed);
    }

    @Override
    public void stop() {
        this.scavenger.getNavigation().stop();
    }
}
