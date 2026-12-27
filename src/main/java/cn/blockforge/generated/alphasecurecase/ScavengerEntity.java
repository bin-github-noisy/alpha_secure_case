package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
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
import net.minecraft.world.entity.decoration.ArmorStand;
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
 * 敌对拾荒者：末日后在废土上游荡、见人就打的拾荒者。
 *
 * <p>生成时随机配装：主手拿一把随机 TaCZ 枪械并装满弹匣（没装 TaCZ 时退回铁剑），
 * 胸甲槽穿一件随机防弹胸挂，插板槽要么空着、要么只装两块低等级插板，身上另带 100~200 发备弹。
 * 手持枪械时直接用这把枪开火（见 {@link ScavengerGunGoal}），走 TaCZ 自己的射击流程：
 * 扣弹、射速、子弹伤害与弹道、枪声都是这把枪本身的数据；贴身、拿了冷兵器或弹药打光才改打近战。
 * 击杀后胸挂一定掉落（连同里面装着的插板），主手武器有一半概率掉落。</p>
 *
 * <p>除了玩家，还把一切友好和中立生物当猎物（村民、铁傀儡、各种动物——只要不是敌对怪物、
 * 也不是同类拾荒者）。挨了打会立刻锁定开枪的人并还击：不管对方在不在视线里、有多远，
 * 都会追上去打，还会把附近的拾荒者一起叫上。不过手持已激活 DSP 无线电收发器
 * （见 {@link DspRadioItem}）的玩家例外：激活时间内拾荒者把他当中立对象，不选他做目标。
 * 但中立只对不先动手的人有效——玩家要是先打了它，它照样记仇还击，还会把附近的同类一起叫上，
 * 哪怕玩家还举着激活的收发器。</p>
 */
public class ScavengerEntity extends Monster implements Gunner {
    /** 拾荒者只配 low tier 插板：钢制（1 级）和陶瓷（2 级）。 */
    private static final int MAX_PLATE_LEVEL = 2;
    /** 主手武器的掉落概率。 */
    private static final float WEAPON_DROP_CHANCE = 0.5F;
    /** 出生时带的备弹区间（发）。 */
    private static final int RESERVE_MIN = 100;
    private static final int RESERVE_MAX = 200;
    /** 中弹后记仇的时长（刻），这段时间内不放开开枪的人。 */
    private static final int REVENGE_TICKS = 400;
    /** 还击时喊人的范围（格）。 */
    private static final double REVENGE_ALERT_RANGE = 16.0;
    /** 存盘键。 */
    private static final String RESERVE_TAG = "ReserveAmmo";
    /** 存盘键：攻城时记下的村庄中心。 */
    private static final String SIEGE_CENTER_TAG = "SiegeCenter";
    /**
     * 自然刷怪时的局部密度闸门：这个半径（格）内活着的拾荒者达到上限就不再刷。
     *
     * <p>上限 3 比一伙满编（2~3 只）刚好卡住：同一片地方只留一伙。
     * 半径一路放宽：最初 24 格内最多 8 只（两伙），后来 32 格内最多 4 只，
     * 再放宽到 {@link #SPAWN_DENSITY_RADIUS} 格内最多一伙，单位面积越来越稀。
     * 以前白天只有拾荒者能在露天刷，它们会把敌对生物刷怪额度吃满，
     * 放眼望去到处是一群一群的。</p>
     *
     * <p>这道闸门是数量控制的主力：白天露天没有别的敌对生物来分摊刷怪额度，
     * 光靠权重压不住（抽不到别的类型时，刷怪尝试还是会落到拾荒者头上），
     * 只有按位置数现有数量才能真正限死一片地方的上限。</p>
     */
    private static final double SPAWN_DENSITY_RADIUS = 60.0;
    private static final int SPAWN_DENSITY_LIMIT = 3;

    /** 枪法系数区间：有的手稳一点，有的纯属乱打；乘在射击 AI 的手抖上。 */
    private static final float GUN_SKILL_MIN = 0.8F;
    private static final float GUN_SKILL_MAX = 1.5F;

    /** 出生配装用的胸挂列表和低等级插板列表：注册完就不再变，缓存一份，省得每只出生都重新筛一遍。 */
    private static volatile List<ChestRigDefinition> spawnRigs;
    private static volatile List<PlateDefinition> spawnPlates;

    /** 备弹（还没塞进弹匣里的子弹数）；打空弹匣后从这里面扣。 */
    private int reserveAmmo;
    /** 这只拾荒者的枪法系数（{@link #GUN_SKILL_MIN}~{@link #GUN_SKILL_MAX}），-1 表示还没摇过。 */
    private float gunSkill = -1.0F;
    /** 这份备弹是不是已经发过了（出生时发一次，读档读回来也算发过）。 */
    private boolean reserveGiven;
    /** 弹匣和备弹都空了，拿枪已经没用，交给近战 AI。 */
    private boolean gunDry;
    /** 正在还击的对象（开枪打它的那个），记仇期间一直盯着他。 */
    private LivingEntity revengeTarget;
    private int revengeTicks;
    /** 扑向村庄时记下的村庄中心（{@link UnVillageGarrison} 发起进攻时设），平时为 null。 */
    private BlockPos siegeCenter;

    public ScavengerEntity(EntityType<? extends ScavengerEntity> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.MOVEMENT_SPEED, 0.27)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new ScavengerGunGoal(this, this));
        this.goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, false));
        // 攻城时（身上带着村庄中心）没敌人就一路往村里推，平时这条 AI 不干活
        this.goalSelector.addGoal(4, new ScavengerSiegeGoal(this, 1.0));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        // 挨打立刻反咬一口（不看距离、不看视线，被远处的枪点了也会找上门）
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setUnseenMemoryTicks(REVENGE_TICKS));
        // 拿着已激活 DSP 无线电收发器的玩家被当成自己人：不选他当目标（先动手打过的除外）
        this.targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 10,
                true, false, (candidate, level) -> !this.isProtectedTarget(candidate)).setUnseenMemoryTicks(300));
        // 友好/中立生物也打：非敌对怪物、非同类、非盔甲架的一切活物
        this.targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 10,
                true, false, ScavengerEntity::isPrey).setUnseenMemoryTicks(300));
    }

    /**
     * 手持已激活 DSP 收发器的玩家：拾荒者对他保持中立。
     * 例外是记仇期间——他先动手打了拾荒者，这 20 秒里收发器护不住他。
     */
    private boolean isProtectedTarget(LivingEntity candidate) {
        if (this.revengeTicks > 0 && candidate == this.revengeTarget) {
            return false;
        }
        return candidate instanceof Player player && DspRadioItem.isProtected(player);
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return !this.isProtectedTarget(target) && super.canAttack(target);
    }

    @Override
    public void setTarget(LivingEntity target) {
        super.setTarget(this.isProtectedTarget(target) ? null : target);
    }

    /**
     * 友好或中立的生物算猎物；敌对怪物、同类拾荒者、盔甲架和玩家不算（玩家由另一个目标 AI 管）。
     * UN 士兵（{@link UnSoldierEntity}）属于中立生物，同样落在这里，所以拾荒者见到 UN 士兵会开打。
     */
    private static boolean isPrey(LivingEntity candidate, ServerLevel level) {
        if (candidate instanceof ScavengerEntity || candidate instanceof Monster
                || candidate instanceof Player || candidate instanceof ArmorStand) {
            return false;
        }
        return candidate.isAlive();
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

    /**
     * 枪法系数：同一只拾荒者的手抖幅度固定按这个系数放大或缩小，
     * 免得它一躲又露头、枪法就变了个样。第一次用到时摇一次数就行。
     */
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
        if (this.siegeCenter != null) {
            output.store(SIEGE_CENTER_TAG, BlockPos.CODEC, this.siegeCenter);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        this.reserveAmmo = Math.max(0, input.getIntOr(RESERVE_TAG, 0));
        this.reserveGiven = true;
        this.siegeCenter = input.read(SIEGE_CENTER_TAG, BlockPos.CODEC).orElse(null);
    }

    // ------------------------------------------------------------ 扑村

    /** 这只拾荒者正在进攻的村庄中心；不是进攻的那批就是 null。 */
    public BlockPos siegeCenter() {
        return this.siegeCenter;
    }

    /** 记下要扑的村庄中心（{@link UnVillageGarrison#startSiege} 刷怪时调用）。 */
    public void setSiegeCenter(BlockPos center) {
        this.siegeCenter = center;
    }

    /** 进攻的拾荒者被打死：立刻从进攻名单里划掉，免得尸体被清掉后进度条卡住。 */
    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (this.level() instanceof ServerLevel serverLevel) {
            UnVillageGarrison.onSiegeScavengerSlain(serverLevel, this.getUUID());
        }
    }

    /**
     * 中弹反击：被打中就把伤害来源认出来（子弹也许只是弹丸，真正的开枪人挂在弹丸的 owner 上），
     * 立刻把他锁成目标、进入记仇状态，并喊上附近的同类拾荒者一起打。
     * 这里不查 {@link #isProtectedTarget}：谁先动手，谁就得挨还击，拿着激活的收发器也不例外。
     */
    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        boolean hurt = super.hurtServer(level, source, amount);
        if (!hurt) {
            return false;
        }
        LivingEntity attacker = resolveAttacker(source);
        if (attacker == null || attacker == this || attacker instanceof ScavengerEntity) {
            return true;
        }
        this.retaliateAgainst(attacker, level);
        return true;
    }

    /** 伤害来源里真正的开火人：直伤来源没有实体时，从弹丸/箭的 owner 上找。 */
    private static LivingEntity resolveAttacker(DamageSource source) {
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
        // 弹药打光的话反击也靠得上近战，这里只负责把目标定下来
        AABB area = this.getBoundingBox().inflate(REVENGE_ALERT_RANGE);
        for (ScavengerEntity ally : level.getEntitiesOfClass(ScavengerEntity.class, area,
                ally -> ally != this && ally.isAlive())) {
            LivingEntity current = ally.getTarget();
            if (current != null && current.isAlive() && current != attacker) {
                continue;
            }
            // 先把同类的记仇记上，再设目标：记仇期间收发器护不住先动手的人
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
        // 目标手里亮出激活的 DSP 收发器（或者中途重新激活）：立刻放弃他
        LivingEntity current = this.getTarget();
        if (current != null && isProtectedTarget(current)) {
            this.setTarget(null);
        }
        if (this.revengeTicks > 0) {
            this.revengeTicks--;
        }
        LivingEntity attacker = this.revengeTarget;
        if (attacker == null) {
            return;
        }
        // 骂完收工：目标死了、打不着了、拿起收发器护住自己了，或者记仇时间到了
        if (this.revengeTicks <= 0 || !attacker.isAlive() || !this.canAttack(attacker)) {
            this.revengeTarget = null;
            this.revengeTicks = 0;
            return;
        }
        // 记仇期间目标被挖墙脚的抢走（视野丢了就会被清空），重新锁回开枪的人
        current = this.getTarget();
        if (current == null || !current.isAlive()) {
            this.setTarget(attacker);
        }
    }

    /**
     * 自然刷怪不看光照：白天野外、夜晚、洞穴，只要位置站得下就能刷
     * （原版敌对生物那套"足够暗才刷"的判定拿掉了，刷怪蛋和命令生成照旧不看光照）。
     *
     * <p>拿掉光照之后位置合法性得自己兜：脚下方块要允许生成（{@code Mob.checkMobSpawnRules}），
     * 站立和头顶这两格都得是能放人的空位（原版 {@code SpawnPlacementTypes.ON_GROUND} 那套），
     * 免得 1.95 格高的拾荒者刷进一格高的夹缝里卡住、或者刷进水里。</p>
     *
     * <p>另外加一道密度闸门：拾荒者是一伙 2~3 只一起刷的，如果附近已经扎堆，
     * 这一只就不刷了——避免好几伙在同一片地方叠成十几二十只，把服务端的寻路和射击 AI 拖慢。
     * 白天也能刷之后这道闸门更要紧：白天本来没别的敌对生物来分刷怪额度，
     * 靠在刷怪点周围 {@link #SPAWN_DENSITY_RADIUS} 格内最多留 {@link #SPAWN_DENSITY_LIMIT} 只
     * （一伙），把同一片地方的数量限死。只会漏掉后面的同伙，不影响已经刷出来的那一伙。</p>
     */
    @Override
    public boolean checkSpawnRules(LevelAccessor level, EntitySpawnReason reason) {
        // 热开关关着时只拦自然刷怪：刷怪蛋、刷怪笼、命令生成照旧放行（见 SpawnSwitch）
        if (!SpawnSwitch.scavengerEnabled() && SpawnSwitch.isNaturalSpawn(reason)) {
            return false;
        }
        if (reason == EntitySpawnReason.SPAWN_ITEM_USE || EntitySpawnReason.ignoresLightRequirements(reason)) {
            return super.checkSpawnRules(level, reason);
        }
        if (level instanceof ServerLevelAccessor serverLevel) {
            BlockPos pos = this.blockPosition();
            // UN 驻防村庄周围 5 个区块（80 格）内不自然刷拾荒者（驻防反击刷的那批不走这条判定）
            if (UnVillageGarrison.isProtected(level, pos)) {
                return false;
            }
            // 不看光照的版本：只留下"脚下方块允许生成"和难度判断
            if (!Monster.checkAnyLightMonsterSpawnRules(ScavengerRegistry.SCAVENGER, serverLevel, reason,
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

    /** 站立和头顶这两格是不是能放下拾荒者身子的空位（碰撞箱 + 流体都在这里判掉）。 */
    private static boolean hasRoomToStand(LevelAccessor level, BlockPos pos) {
        for (int offset = 0; offset <= 1; offset++) {
            BlockPos at = pos.above(offset);
            BlockState state = level.getBlockState(at);
            if (!NaturalSpawner.isValidEmptySpawnBlock(level, at, state, state.getFluidState(),
                    ScavengerRegistry.SCAVENGER)) {
                return false;
            }
        }
        return true;
    }

    /** 周围 {@link #SPAWN_DENSITY_RADIUS} 格内活着的拾荒者是否已经多到不该再刷。 */
    private boolean isAreaCrowded(LevelAccessor level) {
        AABB area = this.getBoundingBox().inflate(SPAWN_DENSITY_RADIUS);
        int living = level.getEntitiesOfClass(ScavengerEntity.class, area,
                other -> other != this && other.isAlive()).size();
        return living >= SPAWN_DENSITY_LIMIT;
    }

    @Override
    public SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty,
                                        EntitySpawnReason reason, SpawnGroupData spawnGroupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, spawnGroupData);
        // 出生带的备弹：100~200 发，弹匣之外另外算
        this.reserveAmmo = this.getRandom().nextIntBetweenInclusive(RESERVE_MIN, RESERVE_MAX);
        this.reserveGiven = true;
        this.gunDry = false;
        equipRandomLoadout(this.getRandom());
        return data;
    }

    /** 主手拿的是不是枪（TaCZ 枪械或实现了其 IGun 接口的物品）。 */
    public static boolean holdsGun(ItemStack stack) {
        return Gunner.holdsGun(stack);
    }

    /**
     * 随机配装：随机 TaCZ 枪械（成本低、伤害低的枪优先，见 {@link RitualLoot#randomTaczGun}）
     * + 随机防弹胸挂 + 零到两块低等级插板。
     */
    private void equipRandomLoadout(RandomSource random) {
        MinecraftServer server = this.level() instanceof ServerLevel serverLevel
                ? serverLevel.getServer()
                : null;
        ItemStack weapon = RitualLoot.randomTaczGun(server, random);
        if (weapon.isEmpty()) {
            // 没装 TaCZ 时也得有把能打人的东西，别空着手站着
            weapon = new ItemStack(Items.IRON_SWORD);
        } else {
            // 出生就把弹匣装满、子弹上膛，之后打空了由射击 AI 自己换弹
            TaczGunUse.loadGun(weapon);
        }
        this.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        this.setDropChance(EquipmentSlot.MAINHAND, WEAPON_DROP_CHANCE);

        List<ChestRigDefinition> rigs = spawnRigs();
        if (rigs.isEmpty()) {
            return;
        }
        ChestRigDefinition rigDefinition = rigs.get(random.nextInt(rigs.size()));
        ItemStack rig = new ItemStack(rigDefinition.item());

        // 三成空胸挂、三成一个插板、三成两个插板，插板只挑等级不超过 2 的低级货
        List<PlateDefinition> lowPlates = spawnPlates();
        int plateCount = random.nextInt(ChestRigItem.PLATE_SLOTS + 1);
        if (!lowPlates.isEmpty() && plateCount > 0) {
            NonNullList<ItemStack> slots = ChestRigItem.slotsOf(rig);
            for (int index = 0; index < Math.min(plateCount, ChestRigItem.PLATE_SLOTS); index++) {
                PlateDefinition plate = lowPlates.get(random.nextInt(lowPlates.size()));
                slots.set(index, new ItemStack(plate.item()));
            }
            ChestRigItem.writeSlots(rig, slots);
        }
        this.setItemSlot(EquipmentSlot.CHEST, rig);
        // 插板也照常给拾荒者加护甲与韧性；胸挂 100% 掉落，连同里面装着的插板一起掉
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

    /** 拾荒者能装的低等级插板（等级不超过 {@link #MAX_PLATE_LEVEL}），注册后缓存一份。 */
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
