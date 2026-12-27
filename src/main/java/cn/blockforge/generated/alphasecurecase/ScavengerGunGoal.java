package cn.blockforge.generated.alphasecurecase;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 持枪生物的射击 AI（拾荒者与 UN 士兵共用）：主手拿着枪时，隔着一段距离点射。
 *
 * <p>开火直接走 TaCZ 自己的服务端持枪流程（见 {@link TaczGunUse}）：枪械由 TaCZ 扣弹、按枪包里的
 * 射速冷却、生成 TaCZ 的子弹实体，伤害、弹道、穿甲、散射、曳光弹和枪声都跟玩家的同一把枪一致。
 * 这里只负责战斗行为——保持交火距离、举枪瞄准、按开火模式决定点射长度、打空后换弹、栓动枪拉栓。
 * 换弹的子弹从拾荒者身上带的备弹里扣（见 {@link Gunner#takeReserve(int)}）；
 * 弹匣和备弹都打光就不再端着空枪，交给近战 AI 拿枪托砸。</p>
 *
 * <p>TaCZ 不在，或者这把枪的 ID 在枪包里查不到时，退回本类自己模拟的射线开火，
 * 保证主手是枪械物品的拾荒者仍然有威胁；主手不是枪（比如没装 TaCZ 时拿的铁剑）时这个 AI 不启用，
 * 交给近战 AI。</p>
 */
public class ScavengerGunGoal extends Goal {
    /** 目标超过这个距离就不由本 AI 接管，先让近战 AI 把怪拉近。 */
    private static final double ENGAGE_RANGE = 32.0;
    /** 停下来开火的距离：比这更远就边举枪边压上去。 */
    private static final double HOLD_RANGE = 12.0;
    /** 举枪瞄准到第一发的时间（刻）。 */
    private static final int AIM_TICKS = 10;
    /** 一轮点射结束后的冷却（刻）。 */
    private static final int COOLDOWN_MIN = 20;
    private static final int COOLDOWN_MAX = 45;
    /** 基础手抖（度）：俯仰和偏航两个轴各自随机偏这么多。 */
    private static final double AIM_JITTER_DEGREES = 2.8;
    /** 距离惩罚：每远 1 格，手抖再大一点（度/格）。 */
    private static final double AIM_JITTER_PER_BLOCK = 0.055;
    /** 打移动靶的惩罚：目标水平速度每 1 格/刻多抖这一点（度）。 */
    private static final double AIM_JITTER_PER_TARGET_SPEED = 6.0;
    /** 手抖幅度上限（度），再远、再飘也封在这里。 */
    private static final double AIM_JITTER_MAX_DEGREES = 5.5;

    // 下面这些只在退回模拟开火时使用
    /** 模拟开火的最大距离。 */
    private static final double FIRE_RANGE = 24.0;
    /** 模拟点射的子弹数。 */
    private static final int BURST_MIN = 2;
    private static final int BURST_MAX = 4;
    /** 模拟开火每发之间的间隔（刻）。 */
    private static final int SHOT_INTERVAL = 6;
    /** 单发基础伤害（未按难度修正）。 */
    private static final float SHOT_DAMAGE = 4.0F;
    /** 弹道散布：每发在瞄准方向上的随机偏移基准（整条宽度，约等于 2.1 度）。 */
    private static final double SPREAD = 0.075;
    /** 模拟开火的散布也随距离放大（每 1 格加一点）。 */
    private static final double SPREAD_PER_BLOCK = 0.003;
    /** 模拟开火的散布也随目标移动速度放大（向量偏移 / (格/刻)）。 */
    private static final double SPREAD_PER_TARGET_SPEED = 0.12;
    /** 模拟开火的散布上限。 */
    private static final double SPREAD_MAX = 0.16;
    /** 弹道粒子每隔多远撒一颗。 */
    private static final double TRACER_STEP = 0.8;

    private final Mob mob;
    private final Gunner gunner;
    private LivingEntity target;
    private int cooldown;
    private int aimTicks;
    private int shotsLeft;
    private int shotTimer;
    private int reloadTicks;
    private int boltTicks;
    /** 已经排上拉栓，等射击冷却过去再真正调用 TaCZ 的拉栓。 */
    private boolean boltPending;
    /** 走 TaCZ 自身的开火流程；失败后本段交战内退回模拟开火。 */
    private boolean realGun;
    /** 已经对哪把枪调用过 TaCZ 的持枪初始化。 */
    private ItemStack preparedGun;
    /** 视线判定的缓存：同一 tick 里 canContinueToUse 和 tick 都要看一次，别对同一条射线做两遍方块裁剪。 */
    private LivingEntity sightTarget;
    private int sightTick = -1;
    private boolean sightResult;

    /** 能不能看见目标；同一 tick 里对同一个目标只算一次。 */
    private boolean hasSight(LivingEntity candidate) {
        int now = this.mob.tickCount;
        if (candidate == this.sightTarget && now == this.sightTick) {
            return this.sightResult;
        }
        boolean visible = this.mob.hasLineOfSight(candidate);
        this.sightTarget = candidate;
        this.sightTick = now;
        this.sightResult = visible;
        return visible;
    }

    public ScavengerGunGoal(Mob mob, Gunner gunner) {
        this.mob = mob;
        this.gunner = gunner;
        this.setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
    }

    @Override
    public boolean canUse() {
        if (!Gunner.holdsGun(this.mob.getMainHandItem())) {
            return false;
        }
        if (this.gunner.isGunDry()) {
            // 弹匣和备弹都打光了，拿枪没得打，交给近战 AI
            return false;
        }
        LivingEntity candidate = this.mob.getTarget();
        if (candidate == null || !candidate.isAlive() || !this.mob.canAttack(candidate)) {
            return false;
        }
        if (this.mob.distanceToSqr(candidate) > ENGAGE_RANGE * ENGAGE_RANGE) {
            return false;
        }
        if (!this.hasSight(candidate)) {
            return false;
        }
        this.target = candidate;
        return true;
    }

    @Override
    public boolean canContinueToUse() {
        LivingEntity candidate = this.mob.getTarget();
        if (candidate == null || candidate != this.target || !candidate.isAlive()
                || !this.mob.canAttack(candidate)) {
            return false;
        }
        if (!Gunner.holdsGun(this.mob.getMainHandItem())) {
            return false;
        }
        return this.mob.distanceToSqr(candidate) <= ENGAGE_RANGE * ENGAGE_RANGE
                && this.hasSight(candidate);
    }

    @Override
    public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override
    public void start() {
        this.cooldown = 0;
        this.shotsLeft = 0;
        this.shotTimer = 0;
        this.aimTicks = 0;
        this.reloadTicks = 0;
        this.boltTicks = 0;
        this.boltPending = false;
        this.realGun = TaczGunUse.available()
                && !TaczGunUse.usesInventoryAmmo(this.mob.getMainHandItem())
                && this.prepareGun();
    }

    @Override
    public void stop() {
        this.mob.getNavigation().stop();
        this.target = null;
        this.cooldown = 0;
        this.shotsLeft = 0;
        this.aimTicks = 0;
        this.shotTimer = 0;
        this.reloadTicks = 0;
        this.boltTicks = 0;
        this.boltPending = false;
    }

    /** 让 TaCZ 的持枪状态认准当前主手这把枪；同一把枪只初始化一次。 */
    private boolean prepareGun() {
        ItemStack held = this.mob.getMainHandItem();
        if (this.preparedGun == held) {
            return true;
        }
        if (!TaczGunUse.prepare(this.mob)) {
            return false;
        }
        this.preparedGun = held;
        return true;
    }

    @Override
    public void tick() {
        LivingEntity candidate = this.target;
        if (candidate == null) {
            return;
        }
        this.mob.getLookControl().setLookAt(candidate, 30.0F, 30.0F);

        double distance = this.mob.distanceTo(candidate);
        boolean canSee = this.hasSight(candidate);
        if (distance > HOLD_RANGE || !canSee) {
            // 太远或者看不见：一边举着枪一边靠近，进了射程就站定
            this.mob.getNavigation().moveTo(candidate, 1.0);
        } else {
            this.mob.getNavigation().stop();
        }

        if (this.realGun) {
            this.tickRealGun(candidate, distance, canSee);
        } else {
            this.tickSimulatedGun(candidate, distance, canSee);
        }
    }

    /** 用 TaCZ 的开火流程打：节奏、弹匣、换弹和拉栓都照枪械数据来。 */
    private void tickRealGun(LivingEntity candidate, double distance, boolean canSee) {
        // 换弹中
        if (this.reloadTicks > 0) {
            this.reloadTicks--;
            if (this.reloadTicks == 0) {
                this.finishReload();
            }
            return;
        }
        // 栓动枪等冷却 / 拉栓中
        if (this.boltTicks > 0) {
            this.boltTicks--;
            if (this.boltTicks == 0 && this.boltPending) {
                this.boltPending = false;
                TaczGunUse.bolt(this.mob);
                TaczGunUse.playSound(this.mob, "bolt", 1.0F, 1.0F);
                this.boltTicks = TaczGunUse.boltTicks(this.mob.getMainHandItem());
            }
            return;
        }
        // 一轮点射打完，冷却期间只是端着枪盯着目标
        if (this.cooldown > 0) {
            this.cooldown--;
            return;
        }
        // 冷却结束：重新举枪瞄准
        if (this.shotsLeft <= 0 && this.aimTicks <= 0) {
            RandomSource random = this.mob.getRandom();
            this.shotsLeft = burstLength();
            this.aimTicks = AIM_TICKS + random.nextInt(6);
            return;
        }
        if (this.aimTicks > 0) {
            this.aimTicks--;
            return;
        }
        if (this.shotTimer > 0) {
            this.shotTimer--;
            return;
        }
        if (this.shotsLeft <= 0 || distance > ENGAGE_RANGE || !canSee) {
            return;
        }
        this.fireWithTacz(candidate);
    }

    /** 换弹收尾：从备弹里抓一个弹匣的子弹塞进枪里；备弹不够就装多少算多少，一发都没有就改打近战。 */
    private void finishReload() {
        ItemStack gun = this.mob.getMainHandItem();
        int taken = this.gunner.takeReserve(TaczGunUse.magazineSize(gun));
        if (taken <= 0) {
            this.gunner.setGunDry(true);
            this.shotsLeft = 0;
            this.aimTicks = 0;
            this.shotTimer = 0;
            return;
        }
        if (TaczGunUse.fillMagazine(gun, taken) <= 0) {
            // TaCZ 那边没接住（枪被换过之类），下一轮交手重新认一次枪
            this.preparedGun = null;
        }
    }

    /** 一次扣扳机打几发：全自动连点几发、半自动一两发、连发模式交给 TaCZ 一次打完。 */
    private int burstLength() {
        RandomSource random = this.mob.getRandom();
        String mode = TaczGunUse.fireMode(this.mob.getMainHandItem());
        return switch (mode) {
            case "BURST" -> 1;
            case "SEMI" -> 1 + random.nextInt(2);
            default -> 3 + random.nextInt(4);
        };
    }

    /** 真开一枪：TaCZ 负责扣弹、冷却、子弹实体和枪声，这里只处理它的回报。 */
    private void fireWithTacz(LivingEntity candidate) {
        float[] aim = this.aimAngles(candidate);
        TaczGunUse.Outcome outcome = TaczGunUse.shoot(this.mob, aim[0], aim[1]);
        switch (outcome) {
            case SUCCESS -> {
                this.shotsLeft--;
                this.shotTimer = TaczGunUse.shootIntervalTicks(this.mob.getMainHandItem());
                if (this.shotsLeft <= 0) {
                    RandomSource random = this.mob.getRandom();
                    this.cooldown = random.nextIntBetweenInclusive(COOLDOWN_MIN, COOLDOWN_MAX);
                }
            }
            case COOL_DOWN -> this.shotTimer = 1;
            case NO_AMMO -> {
                ItemStack gun = this.mob.getMainHandItem();
                if (TaczGunUse.usesInventoryAmmo(gun)) {
                    // 背包直读的枪靠拾荒者自己没法补弹，退回模拟开火
                    this.realGun = false;
                    this.shotsLeft = 0;
                    this.aimTicks = 0;
                    this.shotTimer = 0;
                    this.cooldown = 0;
                    return;
                }
                this.shotsLeft = 0;
                this.aimTicks = 0;
                this.shotTimer = 0;
                this.cooldown = 0;
                if (this.gunner.reserveAmmo() <= 0) {
                    // 备弹也打光了：别再原地空仓换弹挨打，交给近战 AI
                    this.gunner.setGunDry(true);
                    return;
                }
                TaczGunUse.playSound(this.mob, "reload_empty", 1.0F, 1.0F);
                this.reloadTicks = TaczGunUse.reloadTicks(gun);
            }
            case NEED_BOLT -> {
                // TaCZ 的拉栓要等射击冷却结束才受理，先等完冷却再拉，然后再等拉栓动作做完
                this.boltPending = true;
                this.boltTicks = Math.max(2, TaczGunUse.shootIntervalTicks(this.mob.getMainHandItem()) + 1);
                this.shotsLeft = 0;
                this.aimTicks = 0;
                this.shotTimer = 0;
            }
            case NOT_READY -> {
                // 枪被换过或还没初始化：重新认一次枪，下一 tick 再试
                this.preparedGun = null;
                this.realGun = this.prepareGun();
                this.shotTimer = 1;
            }
            case FAILED -> {
                // 枪包查不到这把枪之类的情况：退回模拟开火，别让拾荒者站着挨打
                this.realGun = false;
                this.shotsLeft = 0;
                this.aimTicks = 0;
                this.shotTimer = 0;
                this.cooldown = 0;
            }
        }
    }

    /** 从拾荒者眼睛指向目标躯干，再加一点随机手抖，得到 pitch / yaw。 */
    private float[] aimAngles(LivingEntity candidate) {
        Vec3 from = this.mob.getEyePosition();
        Vec3 to = new Vec3(candidate.getX(), candidate.getY() + candidate.getBbHeight() * 0.7, candidate.getZ());
        double dx = to.x - from.x;
        double dy = to.y - from.y;
        double dz = to.z - from.z;
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90.0F;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        double jitter = aimJitter(horizontal, candidate);
        RandomSource random = this.mob.getRandom();
        yaw += (float) ((random.nextDouble() - 0.5) * 2.0 * jitter);
        pitch += (float) ((random.nextDouble() - 0.5) * 2.0 * jitter);
        return new float[] { pitch, yaw };
    }

    /**
     * 这一发的手抖幅度（度）：基础手抖 + 距离惩罚 + 打移动靶的惩罚，封顶后再乘这只拾荒者的枪法系数。
     *
     * <p>几个数加起来的结果是：贴身（十来格）站定不动的玩家还能被打中几枪，
     * 隔着二三十格或者一直在跑动的目标基本只能吃流弹，一露头就被点掉的体验没了。</p>
     */
    private double aimJitter(double distance, LivingEntity candidate) {
        Vec3 motion = candidate.getDeltaMovement();
        double targetSpeed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        double jitter = AIM_JITTER_DEGREES
                + distance * AIM_JITTER_PER_BLOCK
                + targetSpeed * AIM_JITTER_PER_TARGET_SPEED;
        jitter = Math.min(jitter, AIM_JITTER_MAX_DEGREES);
        return jitter * this.gunner.gunSkill();
    }

    // ---------------------------------------------------------------- 退路：模拟开火

    /** TaCZ 不在或查不到这把枪时的退路：自己按射线判定打点射。 */
    private void tickSimulatedGun(LivingEntity candidate, double distance, boolean canSee) {
        if (this.cooldown > 0) {
            this.cooldown--;
            return;
        }
        if (this.shotsLeft <= 0 && this.aimTicks <= 0) {
            RandomSource random = this.mob.getRandom();
            this.shotsLeft = random.nextIntBetweenInclusive(BURST_MIN, BURST_MAX);
            this.aimTicks = AIM_TICKS + random.nextInt(6);
            return;
        }
        if (this.aimTicks > 0) {
            this.aimTicks--;
            return;
        }
        if (this.shotTimer > 0) {
            this.shotTimer--;
            return;
        }
        if (this.shotsLeft <= 0 || distance > FIRE_RANGE || !canSee) {
            return;
        }
        this.simulateShot(candidate);
        this.shotsLeft--;
        this.shotTimer = SHOT_INTERVAL;
        if (this.shotsLeft <= 0) {
            RandomSource random = this.mob.getRandom();
            this.cooldown = random.nextIntBetweenInclusive(COOLDOWN_MIN, COOLDOWN_MAX);
        }
    }

    /** 模拟打一发：射线判定 + 伤害 + 枪声、硝烟、弹道粒子和命中点烟尘。 */
    private void simulateShot(LivingEntity target) {
        Level level = this.mob.level();
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }
        RandomSource random = this.mob.getRandom();
        Vec3 from = this.mob.getEyePosition();
        Vec3 aimPoint = new Vec3(target.getX(), target.getY() + target.getBbHeight() * 0.7, target.getZ());
        Vec3 direction = aimPoint.subtract(from).normalize();
        Vec3 motion = target.getDeltaMovement();
        double targetSpeed = Math.sqrt(motion.x * motion.x + motion.z * motion.z);
        double spread = SPREAD
                + from.distanceTo(aimPoint) * SPREAD_PER_BLOCK
                + targetSpeed * SPREAD_PER_TARGET_SPEED;
        spread = Math.min(spread, SPREAD_MAX) * this.gunner.gunSkill();
        direction = direction.add(
                (random.nextDouble() - 0.5) * spread,
                (random.nextDouble() - 0.5) * spread,
                (random.nextDouble() - 0.5) * spread).normalize();
        Vec3 reach = from.add(direction.scale(FIRE_RANGE));

        // 先看方块挡在哪儿
        BlockHitResult blockHit = level.clip(new ClipContext(
                from, reach, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this.mob));
        Vec3 blockedAt = blockHit.getType() == HitResult.Type.MISS ? reach : blockHit.getLocation();

        // 再看被挡住的这一截里有没有先后撞上的实体
        Entity hitEntity = findEntityOnPath(serverLevel, from, blockedAt);
        Vec3 impact = blockedAt;
        if (hitEntity != null) {
            impact = hitEntity.getBoundingBox().inflate(0.15).clip(from, blockedAt).orElse(hitEntity.position());
            float damage = SHOT_DAMAGE * difficultyScale(level.getDifficulty());
            hitEntity.hurtServer(serverLevel, level.damageSources().mobAttack(this.mob), damage);
        }

        // 枪口硝烟与火光
        Vec3 muzzle = from.add(direction.scale(0.7));
        serverLevel.sendParticles(ParticleTypes.SMOKE,
                muzzle.x, muzzle.y, muzzle.z, 3, 0.04, 0.04, 0.04, 0.0);
        serverLevel.sendParticles(ParticleTypes.FLAME,
                muzzle.x, muzzle.y, muzzle.z, 1, 0.0, 0.0, 0.0, 0.0);
        // 弹道拖尾
        Vec3 muzzleToImpact = impact.subtract(muzzle);
        double length = muzzleToImpact.length();
        if (length > 0.01) {
            Vec3 step = muzzleToImpact.normalize().scale(TRACER_STEP);
            for (double travelled = 0.0; travelled < length; travelled += TRACER_STEP) {
                Vec3 point = muzzle.add(step.scale(travelled / TRACER_STEP));
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        point.x, point.y, point.z, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
        // 命中点：打中实体冒烟，打中墙崩尘
        serverLevel.sendParticles(hitEntity != null ? ParticleTypes.SMOKE : ParticleTypes.POOF,
                impact.x, impact.y, impact.z, hitEntity != null ? 5 : 3, 0.1, 0.1, 0.1, 0.02);

        float pitch = 1.35F + random.nextFloat() * 0.25F;
        serverLevel.playSound(null, from.x, from.y, from.z,
                SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.HOSTILE, 1.0F, pitch);
    }

    /** 沿射线找最先撞上的可攻击实体；没有就返回 null。 */
    private Entity findEntityOnPath(ServerLevel level, Vec3 from, Vec3 to) {
        AABB search = new AABB(from, to).inflate(1.0);
        List<Entity> candidates = level.getEntities(
                this.mob,
                search,
                entity -> entity instanceof LivingEntity living
                        && entity != this.mob
                        && living.isAlive()
                        && entity.isPickable()
                        && this.mob.canAttack(living));
        Entity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Entity candidate : candidates) {
            var hit = candidate.getBoundingBox().inflate(0.15).clip(from, to);
            if (hit.isEmpty()) {
                continue;
            }
            double distance = from.distanceToSqr(hit.get());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = candidate;
            }
        }
        return nearest;
    }

    private static float difficultyScale(Difficulty difficulty) {
        return switch (difficulty) {
            case PEACEFUL, EASY -> 0.75F;
            case NORMAL -> 1.0F;
            case HARD -> 1.25F;
        };
    }
}
