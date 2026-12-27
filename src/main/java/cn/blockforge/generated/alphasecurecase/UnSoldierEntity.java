package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * 中立的 UN 士兵：维和部队遗留在废土上的士兵，专门清剿敌对生物，尤其和拾荒者势不两立。
 *
 * <p>「中立」指的是<b>不主动打玩家</b>：玩家不先动手，它连瞄准都不会瞄；
 * 但只要玩家（或者任何东西）打了它，它会和队友一起还击。它主动锁定的目标只有敌对怪物
 * （{@link Monster} 的子类——拾荒者正是其中之一），对村民、铁傀儡、动物和其他 UN 士兵都保持友好。
 *
 * <p>配装和拾荒者同一套路子：出生拿一把随机 TaCZ 枪械并装满弹匣（没装 TaCZ 时退回铁剑），
 * 胸甲槽穿一件防弹胸挂并插一到两块插板，身上另带备弹；击杀后胸挂必掉、主手武器有一半概率掉落。
 * 射击 AI 与拾荒者共用 {@link ScavengerGunGoal}，区别是 UN 士兵训练有素：
 * 枪法系数更低（{@link #GUN_SKILL_MIN}~{@link #GUN_SKILL_MAX}，拾荒者是 0.8~1.5），
 * 备弹更多，移动也略快。
 *
 * <p>玩家用 UN 军用呼号电话（{@link UnFieldPhoneItem}）呼号时，周围 2 区块内的士兵会被召来跟随玩家 2 分钟：
 * 跟着走、替玩家还手，玩家这段时间里打它们也不会还手（见 {@link #startGuard}）。
 * 但要是玩家身上拿着 DSP 无线电收发器（{@link DspRadioItem}），UN 部队把它当成敌台，
 * 这些士兵会立刻翻脸，主动攻击拿着收发器的人（见 {@link #isRadioCarrier}）。
 */
public class UnSoldierEntity extends PathfinderMob implements Gunner {
    /** 主手武器的掉落概率。 */
    private static final float WEAPON_DROP_CHANCE = 0.5F;
    /** UN 头盔的掉落概率。 */
    private static final float HELMET_DROP_CHANCE = 0.5F;
    /** 出生时带的备弹区间（发）。 */
    private static final int RESERVE_MIN = 120;
    private static final int RESERVE_MAX = 240;
    /** 中弹后记仇的时长（刻），这段时间内不放开开枪的人。 */
    private static final int REVENGE_TICKS = 400;
    /** 还击时喊人的范围（格）。 */
    private static final double REVENGE_ALERT_RANGE = 16.0;
    /** 枪法系数区间：训练有素的士兵，比拾荒者稳得多（乘在射击 AI 的手抖上，越小越准）。 */
    private static final float GUN_SKILL_MIN = 0.5F;
    private static final float GUN_SKILL_MAX = 0.9F;
    /** UN 士兵能装的插板等级上限。 */
    private static final int MAX_PLATE_LEVEL = 3;
    /** 存盘键。 */
    private static final String RESERVE_TAG = "ReserveAmmo";
    /** 呼号电话召来的跟随时长（刻）：2 分钟。 */
    private static final int GUARD_TICKS = UnFieldPhoneItem.CALL_GUARD_TICKS;
    /** 跟着的主人在这个距离（格）内才算还在身边，再远就跟丢了。 */
    private static final double GUARD_BREAK_RANGE = 48.0;
    /** 保护主人时，留意主人身边这个范围（格）内的敌对怪物。 */
    private static final double GUARD_ALERT_RANGE = 16.0;
    /** 保护主人时还手的记仇时长（刻），和被打中后还击一样。 */
    private static final int GUARD_REVENGE_TICKS = 400;
    /** 存盘键：跟随剩余刻数、跟随的玩家 UUID。 */
    private static final String GUARD_TICKS_TAG = "GuardTicks";
    private static final String GUARD_OWNER_TAG = "GuardOwner";

    /**
     * 自然刷怪时的局部密度闸门：这个半径（格）内活着的 UN 士兵达到上限就不再刷。
     *
     * <p>数值与拾荒者（{@code ScavengerEntity} 的同名字段）完全一致：60 格内最多 3 只，
     * 也就是同一片地方只留一伙（满编 2~3 只）。以前这里是 64 格内最多 1 只，
     * 比拾荒者稀得多；玩家要求两者的刷新几率相同，所以连这道闸门也一起对齐了。</p>
     */
    private static final double SPAWN_DENSITY_RADIUS = 60.0;
    private static final int SPAWN_DENSITY_LIMIT = 3;

    /** 出生配装用的胸挂列表和插板列表：注册完就不再变，缓存一份。 */
    private static volatile List<ChestRigDefinition> spawnRigs;
    private static volatile List<PlateDefinition> spawnPlates;

    /** 备弹（还没塞进弹匣里的子弹数）；打空弹匣后从这里面扣。 */
    private int reserveAmmo;
    /** 这只士兵的枪法系数（{@link #GUN_SKILL_MIN}~{@link #GUN_SKILL_MAX}），-1 表示还没摇过。 */
    private float gunSkill = -1.0F;
    /** 这份备弹是不是已经发过了（出生时发一次，读档读回来也算发过）。 */
    private boolean reserveGiven;
    /** 弹匣和备弹都空了，拿枪已经没用，交给近战 AI。 */
    private boolean gunDry;
    /** 正在还击的对象（开枪打它的那个），记仇期间一直盯着他。 */
    private LivingEntity revengeTarget;
    private int revengeTicks;
    /** 呼号电话召来的跟随还剩多少刻，0 表示没在跟随。 */
    private int guardTicks;
    /** 跟着的玩家 UUID，没在跟随时为 null。 */
    private UUID guardOwner;

    public UnSoldierEntity(EntityType<? extends UnSoldierEntity> type, Level level) {
        super(type, level);
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 24.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.30)
                .add(Attributes.FOLLOW_RANGE, 36.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.15);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        // 呼号电话召来的跟随：没敌人目标时才跑，有敌人就交给下面的战斗 AI
        this.goalSelector.addGoal(1, new UnGuardGoal(this, 1.15));
        this.goalSelector.addGoal(2, new ScavengerGunGoal(this, this));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, false));
        // 驻防村庄里的士兵跑远了就回村子站岗（没敌人时）
        this.goalSelector.addGoal(4, new UnGarrisonPostGoal(this, 1.05));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        // 挨打立刻还击（玩家先动手、拾荒者先开枪都算）
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setUnseenMemoryTicks(REVENGE_TICKS));
        // 拿着 DSP 无线电收发器的玩家被当成敌台：主动锁定并开火
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10,
                true, false, UnSoldierEntity::isRadioTarget).setUnseenMemoryTicks(300));
        // 主动清剿敌对怪物：拾荒者是 Monster 的子类，所以这条同时管「与拾荒者敌对」。
        // 爬行者不碰：打它会被贴脸炸到，中立单位犯不着。
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Monster.class, 10,
                true, false, UnSoldierEntity::isHostileTarget).setUnseenMemoryTicks(300));
    }

    /** 该主动攻击的目标：活着的敌对怪物，爬行者除外。 */
    private static boolean isHostileTarget(LivingEntity candidate, ServerLevel level) {
        if (candidate instanceof Creeper) {
            return false;
        }
        return candidate instanceof Monster && candidate.isAlive();
    }

    /**
     * 玩家手里是不是拿着 DSP 无线电收发器（主手或副手都算，激活与否都算）。
     * UN 士兵把它当成敌台，见到这种人主动开火；呼号电话在这种状态下也打不通。
     */
    public static boolean isRadioCarrier(LivingEntity candidate) {
        if (!(candidate instanceof Player player)) {
            return false;
        }
        return player.getMainHandItem().getItem() instanceof DspRadioItem
                || player.getOffhandItem().getItem() instanceof DspRadioItem;
    }

    /** 目标筛选用的两参版本：拿着 DSP 收发器的玩家就是敌台携带者（戴着 UN 身份牌的除外）。 */
    private static boolean isRadioTarget(LivingEntity candidate, ServerLevel level) {
        if (candidate instanceof Player player && UnMissionBadgeItem.isWorn(player)) {
            return false;
        }
        return isRadioCarrier(candidate);
    }

    /**
     * 是不是自己这边的人：呼号电话召来的护卫，或者戴着 UN 特派团身份牌的玩家。
     * 这两种人 UN 士兵都不主动打，对方先动手也不还手。
     */
    boolean isFriendlyPlayer(Player player) {
        return player != null && (this.isGuardingPlayer(player) || UnMissionBadgeItem.isWorn(player));
    }

    /** 只打敌对怪物、拿着 DSP 收发器的玩家和先动手的人；同类和自己人不打。 */
    @Override
    public boolean canAttack(LivingEntity target) {
        if (target instanceof UnSoldierEntity) {
            return false;
        }
        if (target instanceof Player player && this.isFriendlyPlayer(player)) {
            return false;
        }
        return super.canAttack(target);
    }

    @Override
    public void setTarget(LivingEntity target) {
        if (target instanceof UnSoldierEntity
                || target instanceof Player player && this.isFriendlyPlayer(player)) {
            target = null;
        }
        super.setTarget(target);
    }

    // ------------------------------------------------------------ 呼号电话召来的跟随与护卫

    /** 被呼号电话点名：接下来 {@link #GUARD_TICKS} 刻跟着这名玩家、替他挡刀。 */
    public void startGuard(Player owner) {
        if (owner == null) {
            return;
        }
        this.guardOwner = owner.getUUID();
        this.guardTicks = GUARD_TICKS;
        // 之前跟主人有过节（打过它）的，呼号一响就旧账一笔勾销
        if (this.revengeTarget == owner) {
            this.revengeTarget = null;
            this.revengeTicks = 0;
        }
        if (this.getTarget() == owner) {
            this.setTarget(null);
        }
        this.setLastHurtByMob(null);
    }

    /** 是否正在给这名玩家当护卫（还在跟随时间内、主人也没举着 DSP 收发器）。 */
    public boolean isGuardingPlayer(Player player) {
        return this.guardTicks > 0 && player != null && player.getUUID().equals(this.guardOwner)
                && !isRadioCarrier(player);
    }

    /** 按 UUID 把主人捞出来：下线、换维度、死了、观战都算不在。不看手里拿没拿收发器。 */
    private Player guardedPlayer() {
        if (this.guardTicks <= 0 || this.guardOwner == null
                || !(this.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        Player owner = serverLevel.getPlayerByUUID(this.guardOwner);
        if (owner == null || !owner.isAlive() || owner.isSpectator() || owner.level() != this.level()) {
            return null;
        }
        return owner;
    }

    /** 当前跟着的玩家；主人不在身边或者举着 DSP 收发器时返回 null。 */
    public Player guardOwner() {
        Player owner = this.guardedPlayer();
        return owner == null || isRadioCarrier(owner) ? null : owner;
    }

    /** 主人挨打时，跟着他的士兵一起把动手的人记成仇人。 */
    public static void defendOwner(ServerLevel level, Player owner, LivingEntity attacker) {
        if (owner == null || attacker == null || attacker == owner) {
            return;
        }
        AABB area = owner.getBoundingBox().inflate(GUARD_BREAK_RANGE);
        for (UnSoldierEntity soldier : level.getEntitiesOfClass(UnSoldierEntity.class, area,
                soldier -> soldier.isAlive() && soldier.isGuardingPlayer(owner))) {
            soldier.defendAgainst(attacker);
        }
    }

    /** 替主人还手：锁定动手的人、记仇一会儿；不喊附近的同类，免得整片 UN 都跟着结仇。 */
    private void defendAgainst(LivingEntity attacker) {
        if (!this.canAttack(attacker)) {
            return;
        }
        this.revengeTarget = attacker;
        this.revengeTicks = Math.max(this.revengeTicks, GUARD_REVENGE_TICKS);
        this.setLastHurtByMob(attacker);
        this.setTarget(attacker);
    }

    /** 每刻维护跟随状态：主人没了、举着收发器或者跑远了就收队，顺便盯着主人身边的敌对怪物。 */
    private void tickGuard() {
        if (this.guardTicks <= 0) {
            return;
        }
        Player owner = this.guardOwner();
        if (owner == null) {
            // 主人不在了、换维度了或者举着 DSP 收发器
            this.guardTicks = 0;
            this.guardOwner = null;
            return;
        }
        if (this.distanceToSqr(owner) > GUARD_BREAK_RANGE * GUARD_BREAK_RANGE) {
            this.guardTicks = 0;
            this.guardOwner = null;
            return;
        }
        this.guardTicks--;
        LivingEntity target = this.getTarget();
        // 每半秒扫一次主人身边的怪物就够，别每刻都把范围里的实体翻一遍
        if ((target == null || !target.isAlive()) && this.tickCount % 10 == 0) {
            LivingEntity threat = this.findThreatNear(owner);
            if (threat != null) {
                this.setTarget(threat);
            }
        }
    }

    /** 主人身边最近的敌对怪物（爬行者不算）。 */
    private LivingEntity findThreatNear(Player owner) {
        if (!(this.level() instanceof ServerLevel serverLevel)) {
            return null;
        }
        AABB area = owner.getBoundingBox().inflate(GUARD_ALERT_RANGE);
        LivingEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Monster monster : serverLevel.getEntitiesOfClass(Monster.class, area,
                monster -> monster.isAlive() && !(monster instanceof Creeper))) {
            if (!this.canAttack(monster)) {
                continue;
            }
            double distance = this.distanceToSqr(monster);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = monster;
            }
        }
        return nearest;
    }

    // ------------------------------------------------------------ 备弹与中弹反击

    /** 还剩多少发备弹。 */
    @Override
    public int reserveAmmo() {
        this.giveReserveIfNeeded();
        return this.reserveAmmo;
    }

    /** 从备弹里取走最多 wanted 发，返回实际取到的发数。 */
    @Override
    public int takeReserve(int wanted) {
        this.giveReserveIfNeeded();
        int taken = Math.min(Math.max(0, wanted), this.reserveAmmo);
        this.reserveAmmo -= taken;
        return taken;
    }

    /** 补发备弹：正常出生时 finalizeSpawn 已经发过了，这里兜住 /summon 这类没走那条路的个体。 */
    private void giveReserveIfNeeded() {
        if (this.reserveGiven) {
            return;
        }
        this.reserveGiven = true;
        if (this.reserveAmmo <= 0) {
            this.reserveAmmo = this.getRandom().nextIntBetweenInclusive(RESERVE_MIN, RESERVE_MAX);
        }
    }

    /** 枪法系数：每只士兵固定摇一次，免得一躲又露头、枪法就变了个样。 */
    @Override
    public float gunSkill() {
        if (this.gunSkill < 0.0F) {
            RandomSource random = this.getRandom();
            this.gunSkill = GUN_SKILL_MIN
                    + random.nextFloat() * (GUN_SKILL_MAX - GUN_SKILL_MIN);
        }
        return this.gunSkill;
    }

    /** 枪和备弹都打光了。 */
    @Override
    public boolean isGunDry() {
        return this.gunDry;
    }

    @Override
    public void setGunDry(boolean dry) {
        this.gunDry = dry;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt(RESERVE_TAG, this.reserveAmmo);
        if (this.guardTicks > 0 && this.guardOwner != null) {
            output.putInt(GUARD_TICKS_TAG, this.guardTicks);
            output.putString(GUARD_OWNER_TAG, this.guardOwner.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.reserveAmmo = Math.max(0, input.getIntOr(RESERVE_TAG, 0));
        this.reserveGiven = true;
        this.guardTicks = Math.max(0, input.getIntOr(GUARD_TICKS_TAG, 0));
        String savedOwner = input.getStringOr(GUARD_OWNER_TAG, "");
        if (savedOwner.isEmpty()) {
            this.guardOwner = null;
        } else {
            try {
                this.guardOwner = UUID.fromString(savedOwner);
            } catch (IllegalArgumentException e) {
                this.guardOwner = null;
                this.guardTicks = 0;
            }
        }
    }

    /**
     * 中弹反击：被打中就把伤害来源认出来（子弹的 owner 挂在弹丸上），锁成目标、进入记仇状态，
     * 并喊上附近的 UN 士兵一起还击。玩家先动手的话，中立关系到此为止。
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (!hurt) {
            return false;
        }
        LivingEntity attacker = resolveAttacker(source);
        if (attacker == null || attacker == this || attacker instanceof UnSoldierEntity) {
            return true;
        }
        // 自己人（呼号电话召来的主人、戴着 UN 身份牌的友好方）动手打它也不还手
        if (attacker instanceof Player player && this.isFriendlyPlayer(player)) {
            return true;
        }
        this.retaliateAgainst(attacker, level);
        return true;
    }

    /** 伤害来源里真正的开火人：直伤来源没有实体时，从弹丸/箭的 owner 上找。 */
    static LivingEntity resolveAttacker(DamageSource source) {
        Entity causing = source.getEntity();
        if (causing instanceof LivingEntity living) {
            return living;
        }
        Entity direct = source.getDirectEntity();
        if (direct instanceof OwnableEntity ownable && ownable.getOwner() instanceof LivingEntity owner) {
            return owner;
        }
        return causing instanceof OwnableEntity ownable && ownable.getOwner() instanceof LivingEntity owner
                ? owner : null;
    }

    /** 锁定开枪的人，进入记仇状态，并让附近的同类一起上。 */
    private void retaliateAgainst(LivingEntity attacker, ServerLevel level) {
        this.revengeTarget = attacker;
        this.revengeTicks = REVENGE_TICKS;
        this.setLastHurtByMob(attacker);
        this.setTarget(attacker);
        AABB area = this.getBoundingBox().inflate(REVENGE_ALERT_RANGE);
        for (UnSoldierEntity ally : level.getEntitiesOfClass(UnSoldierEntity.class, area,
                ally -> ally != this && ally.isAlive())) {
            LivingEntity current = ally.getTarget();
            if (current != null && current.isAlive() && current != attacker) {
                continue;
            }
            ally.revengeTarget = attacker;
            ally.revengeTicks = Math.max(ally.revengeTicks, REVENGE_TICKS);
            ally.setLastHurtByMob(attacker);
            ally.setTarget(attacker);
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }
        if (this.revengeTicks > 0) {
            this.revengeTicks--;
        }
        // 呼号电话召来的跟随：到点收队；主人一掏出 DSP 收发器就翻脸
        if (this.guardTicks > 0) {
            Player owner = this.guardedPlayer();
            if (owner != null && isRadioCarrier(owner)) {
                this.guardTicks = 0;
                this.guardOwner = null;
                this.setTarget(owner);
            } else {
                this.tickGuard();
            }
        }
        // 目标手里收起了 DSP 收发器：不再把他当敌台（先动过手的记仇对象除外）
        LivingEntity radioCheck = this.getTarget();
        if (radioCheck instanceof Player player && !isRadioCarrier(player)
                && player != this.revengeTarget) {
            this.setTarget(null);
        }
        LivingEntity attacker = this.revengeTarget;
        if (attacker == null) {
            return;
        }
        // 骂完收工：目标死了、打不着了，或者记仇时间到了
        if (this.revengeTicks <= 0 || !attacker.isAlive() || !this.canAttack(attacker)) {
            this.revengeTarget = null;
            this.revengeTicks = 0;
            return;
        }
        // 记仇期间目标被挖墙脚的抢走（视野丢了就会被清空），重新锁回开枪的人
        LivingEntity current = this.getTarget();
        if (current == null || !current.isAlive()) {
            this.setTarget(attacker);
        }
    }

    /**
     * 自然刷怪不看光照：白天野外、夜晚、洞穴，只要位置站得下就能刷（和拾荒者同一套规则），
     * 另外加一道局部密度闸门，见 {@link #SPAWN_DENSITY_RADIUS}。
     */
    @Override
    public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        // 热开关关着时只拦自然刷怪：刷怪蛋、刷怪笼、命令生成照旧放行（见 SpawnSwitch）
        if (!SpawnSwitch.unSoldierEnabled() && SpawnSwitch.isNaturalSpawn(reason)) {
            return false;
        }
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || EntitySpawnReason.ignoresLightRequirements(reason)) {
            return super.checkSpawnRules(level, reason);
        }
        if (level instanceof ServerLevelAccessor serverLevel) {
            BlockPos pos = this.blockPosition();
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                return false;
            }
            // 不看光照：只留下"脚下方块允许生成"这一条
            if (!Mob.checkMobSpawnRules(UnSoldierRegistry.UN_SOLDIER, serverLevel, reason,
                    pos, this.getRandom())) {
                return false;
            }
            if (!hasRoomToStand(serverLevel, pos)) {
                return false;
            }
            return !this.isAreaCrowded(level);
        }
        return super.checkSpawnRules(level, reason);
    }

    /** 站立和头顶这两格是不是能放下士兵身子的空位。 */
    private static boolean hasRoomToStand(LevelAccessor level, BlockPos pos) {
        for (int offset = 0; offset <= 1; offset++) {
            BlockPos at = pos.above(offset);
            BlockState state = level.getBlockState(at);
            if (!NaturalSpawner.isValidEmptySpawnBlock(level, at, state, state.getFluidState(),
                    UnSoldierRegistry.UN_SOLDIER)) {
                return false;
            }
        }
        return true;
    }

    /** 周围 {@link #SPAWN_DENSITY_RADIUS} 格内活着的 UN 士兵是否已经多到不该再刷。 */
    private boolean isAreaCrowded(LevelAccessor level) {
        AABB area = this.getBoundingBox().inflate(SPAWN_DENSITY_RADIUS);
        int living = level.getEntitiesOfClass(UnSoldierEntity.class, area,
                other -> other != this && other.isAlive()).size();
        return living >= SPAWN_DENSITY_LIMIT;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnGroupData);
        this.reserveAmmo = this.getRandom().nextIntBetweenInclusive(RESERVE_MIN, RESERVE_MAX);
        this.reserveGiven = true;
        this.gunDry = false;
        this.equipRandomLoadout(this.getRandom());
        return data;
    }

    /**
     * 随机配装：随机 TaCZ 枪械（与拾荒者同一枪池）并装满弹匣
     * + 一顶 UN 头盔 + 随机防弹胸挂 + 一到两块插板（等级上限 3，比拾荒者的 2 级好）。
     */
    private void equipRandomLoadout(RandomSource random) {
        MinecraftServer server = this.level() instanceof ServerLevel serverLevel
                ? serverLevel.getServer()
                : null;
        ItemStack weapon = RitualLoot.randomTaczGun(server, random);
        if (weapon.isEmpty()) {
            weapon = new ItemStack(Items.IRON_SWORD);
        } else {
            TaczGunUse.loadGun(weapon);
        }
        this.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        this.setDropChance(EquipmentSlot.MAINHAND, WEAPON_DROP_CHANCE);

        // 维和士兵的制式头盔：只要身上没有别的头盔就给它戴上（/summon 之类也不会漏）
        if (!(this.getItemBySlot(EquipmentSlot.HEAD).getItem() instanceof UnHelmetItem)) {
            this.setItemSlot(EquipmentSlot.HEAD, new ItemStack(UnHelmetItem.INSTANCE));
            this.setDropChance(EquipmentSlot.HEAD, HELMET_DROP_CHANCE);
        }

        List<ChestRigDefinition> rigs = spawnRigs();
        if (rigs.isEmpty()) {
            return;
        }
        ChestRigDefinition rigDefinition = rigs.get(random.nextInt(rigs.size()));
        ItemStack rig = new ItemStack(rigDefinition.item());

        List<PlateDefinition> plates = spawnPlates();
        int plateCount = 1 + random.nextInt(ChestRigItem.PLATE_SLOTS);
        if (!plates.isEmpty()) {
            NonNullList<ItemStack> slots = ChestRigItem.slotsOf(rig);
            for (int index = 0; index < Math.min(plateCount, ChestRigItem.PLATE_SLOTS); index++) {
                PlateDefinition plate = plates.get(random.nextInt(plates.size()));
                slots.set(index, new ItemStack(plate.item()));
            }
            ChestRigItem.writeSlots(rig, slots);
        }
        this.setItemSlot(EquipmentSlot.CHEST, rig);
        ChestRigArmor.apply(this);
        this.setGuaranteedDrop(EquipmentSlot.CHEST);
    }

    /** 全部胸挂定义（注册后不再变，缓存一份）。 */
    private static List<ChestRigDefinition> spawnRigs() {
        List<ChestRigDefinition> cached = spawnRigs;
        if (cached == null) {
            cached = ChestRigRegistry.definitions();
            spawnRigs = cached;
        }
        return cached;
    }

    /** 主手拿的是不是枪（TaCZ 枪械或实现了其 IGun 接口的物品）。 */
    public static boolean holdsGun(ItemStack stack) {
        return Gunner.holdsGun(stack);
    }

    /** UN 士兵能装的插板（等级不超过 {@link #MAX_PLATE_LEVEL}），注册后缓存一份。 */
    private static List<PlateDefinition> spawnPlates() {
        List<PlateDefinition> cached = spawnPlates;
        if (cached == null) {
            cached = ChestRigRegistry.plateDefinitions().stream()
                    .filter(plate -> plate.level() <= MAX_PLATE_LEVEL && plate.item() != null)
                    .toList();
            spawnPlates = cached;
        }
        return cached;
    }
}
