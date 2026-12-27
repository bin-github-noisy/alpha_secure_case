package cn.blockforge.generated.alphasecurecase;

import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * UN 驻防士兵的守村 AI：驻防村庄里的 UN 士兵离村子中心超过 16 格、又没敌人可打时，
 * 走回村子中心附近站岗；有敌人目标时让位给射击 / 近战 AI。
 */
public class UnGarrisonPostGoal extends Goal {
    /** 离村子中心超过这个距离（格）才往回走。 */
    private static final double LEASH_START = 16.0;
    /** 走回这个距离（格）以内就算回到岗位。 */
    private static final double LEASH_STOP = 8.0;

    private final UnSoldierEntity soldier;
    private final double speed;

    public UnGarrisonPostGoal(UnSoldierEntity soldier, double speed) {
        this.soldier = soldier;
        this.speed = speed;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        BlockPos center = this.center();
        if (center == null || this.hasEnemyTarget()) {
            return false;
        }
        return this.soldier.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5,
                center.getZ() + 0.5) > LEASH_START * LEASH_START;
    }

    @Override
    public boolean canContinueToUse() {
        BlockPos center = this.center();
        if (center == null || this.hasEnemyTarget()) {
            return false;
        }
        return this.soldier.distanceToSqr(center.getX() + 0.5, center.getY() + 0.5,
                center.getZ() + 0.5) > LEASH_STOP * LEASH_STOP;
    }

    private BlockPos center() {
        return UnVillageGarrison.garrisonCenterAt(this.soldier.level(), this.soldier.blockPosition());
    }

    /** 身上是不是挂着活着的敌人目标。 */
    private boolean hasEnemyTarget() {
        var target = this.soldier.getTarget();
        return target != null && target.isAlive();
    }

    @Override
    public void tick() {
        BlockPos center = this.center();
        if (center == null) {
            return;
        }
        this.soldier.getNavigation().moveTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, this.speed);
    }

    @Override
    public void stop() {
        this.soldier.getNavigation().stop();
    }
}
