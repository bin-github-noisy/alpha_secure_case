package cn.blockforge.generated.alphasecurecase;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * UN 驻防村庄：戴着 UN 特派团身份牌（{@link UnMissionBadgeItem}）走进还没驻防的村庄时触发的整套流程。
 *
 * <ol>
 *   <li><b>触发</b>：玩家戴着身份牌进入村庄（以村子的钟 POI 为准，找不到钟就按 48 格内至少 2 个村民的中心算），
 *       且这个村子既没驻防过、也没正在打，就在村庄外围 30~44 格处刷 4~6 名拾荒者扑向村庄。</li>
 *   <li><b>进度条</b>：服务端每刻把进度（已击退数 / 总数）发给戴着身份牌的玩家，
 *       客户端 HUD 显示【联合国部队驻扎中】进度条（见 {@code VillageGarrisonHud}）。</li>
 *   <li><b>击退成功</b>：进攻的拾荒者全数倒下后进度条满，村庄变成 UN 驻防村庄（写进存档）。</li>
 *   <li><b>驻防维持</b>：驻防村庄每 5 秒数一次活着的 UN 士兵，少于 6 名就补到 6 名
 *       （最多补到 10 名，超过 10 名不再补），补出来的士兵强制留档、不会自然消失。</li>
 *   <li><b>驻防效果</b>：村庄周围 5 个区块（80 格）内拾荒者不再自然刷新（{@link #isProtected}），
 *       村民对戴身份牌的玩家好感加满（交易打折），
 *       村子里的 UN 士兵和铁傀儡都不对戴身份牌的玩家动手。</li>
 * </ol>
 *
 * <p>驻防村庄和进行中的进攻都写进主存档的 SavedData；玩家下线或跑出村子太远超过 30 秒，
 * 这次进攻作废、残余拾荒者撤走，2 分钟后才能再次触发。</p>
 */
public final class UnVillageGarrison {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    /** 认村庄的范围：村庄中心离玩家多近算进了这个村（格）。 */
    public static final int VILLAGE_RADIUS = 64;
    /** 驻防时数士兵 / 补刷士兵的范围（格）。 */
    public static final int GARRISON_RADIUS = 48;
    /** 驻防村庄的拾荒者禁刷半径：5 个区块 = 80 格。 */
    public static final int PROTECT_RADIUS = 80;
    /** 一次进攻来的拾荒者数量区间。 */
    public static final int SIEGE_MIN_SCAVENGERS = 4;
    public static final int SIEGE_MAX_SCAVENGERS = 6;
    /** 驻防村庄常驻 UN 士兵下限与上限。 */
    public static final int GARRISON_MIN = 6;
    public static final int GARRISON_MAX = 10;
    /** 进攻的拾荒者刷在村庄外围这个距离区间（格）。 */
    private static final int OUTSKIRT_MIN = 30;
    private static final int OUTSKIRT_MAX = 44;
    /** 玩家离开 / 下线多久（刻）算这次进攻作废：30 秒。 */
    private static final int SIEGE_ABORT_TICKS = 600;
    /** 进攻作废后这个村子多久才能再触发（刻）：2 分钟。 */
    private static final int FAIL_COOLDOWN_TICKS = 2400;
    /** 村民好感刷到这个数（交易折扣给满），以及刷好感的节流间隔（刻）。 */
    private static final int VILLAGER_REPUTATION_TARGET = 100;
    private static final int GOSSIP_INTERVAL_TICKS = 100;

    /** HUD 状态：0 不显示、1 进攻中、2 驻防中。 */
    public static final int STATE_NONE = 0;
    public static final int STATE_SIEGE = 1;
    public static final int STATE_GARRISON = 2;

    /** 驻防村庄缓存：拾荒者刷怪判定每只都要查，不能每次都去翻存档。 */
    private static volatile List<Garrison> cache = List.of();
    /** 每个玩家上次刷村民好感的游戏刻，避免每刻都翻一遍村民列表。 */
    private static final Map<UUID, Long> LAST_GOSSIP = new HashMap<>();
    /** 进攻作废后的冷却（只记在内存里，重启后清零）。 */
    private static final Map<String, Long> FAIL_COOLDOWN = new HashMap<>();

    private UnVillageGarrison() {
    }

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> publish(state(server)));
    }

    // ------------------------------------------------------------ 状态查询（给外面用的）

    /**
     * 这个位置是不是落在某个 UN 驻防村庄周围 5 个区块里。
     * 拾荒者的自然刷怪判定调它：落进来就不刷。
     */
    public static boolean isProtected(LevelAccessor level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        String dimension = dimensionKey(serverLevel);
        for (Garrison garrison : cache) {
            if (garrison.dimension().equals(dimension)
                    && horizontalDistance(pos, garrison.center()) <= PROTECT_RADIUS) {
                return true;
            }
        }
        return false;
    }

    /** 这个位置所在的 UN 驻防村庄中心（UN 士兵守村 AI 用），不在驻防村里返回 null。 */
    public static BlockPos garrisonCenterAt(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return null;
        }
        Garrison garrison = garrisonNear(serverLevel, pos, VILLAGE_RADIUS);
        return garrison == null ? null : garrison.center();
    }

    // ------------------------------------------------------------ 每 20 刻走一遍

    public static void tick(MinecraftServer server) {
        State state = state(server);
        long now = server.getTickCount();
        advanceSieges(server, state, now);
        maintainGarrisons(server, state);
        for (ServerLevel level : (Iterable<ServerLevel>) server.getAllLevels()) {
            for (Object object : level.players()) {
                if (object instanceof ServerPlayer player) {
                    tickPlayer(level, state, player, now);
                }
            }
        }
    }

    /** 推进进行中的进攻：数残余拾荒者、玩家跑了就作废、清空就立驻防。 */
    private static void advanceSieges(MinecraftServer server, State state, long now) {
        Iterator<Siege> iterator = state.sieges.iterator();
        while (iterator.hasNext()) {
            Siege siege = iterator.next();
            ServerLevel level = levelOf(server, siege.dimension());
            if (level == null) {
                iterator.remove();
                state.setDirty();
                continue;
            }
            int alive = countAliveScavengers(level, siege);
            int missing = countMissingScavengers(level, siege);
            // 名单是"还活着的攻城拾荒者"：倒下时就已经被划掉（见 #onSiegeScavengerSlain），
            // 所以这里要同时没有活着的、也没有"区块没加载查不到"的，才算击退成功
            if (alive == 0 && missing == 0) {
                // 进攻的拾荒者全数倒下：村庄成为 UN 驻防村庄
                iterator.remove();
                state.setDirty();
                establishGarrison(level, state, siege.center());
                ServerPlayer owner = siege.owner() == null ? null
                        : server.getPlayerList().getPlayer(siege.owner());
                if (owner != null) {
                    owner.sendSystemMessage(Component.translatable("message.alpha_secure_case.un_garrison_established")
                            .withStyle(ChatFormatting.AQUA));
                    owner.sendOverlayMessage(Component.translatable(
                            "message.alpha_secure_case.un_garrison_established").withStyle(ChatFormatting.AQUA));
                }
                level.playSound(null, siege.center(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1.0F, 1.2F);
                for (ServerPlayer nearby : playersNear(level, siege.center(), VILLAGE_RADIUS + 32)) {
                    sendStatus(nearby, statusGarrison(level, siege.center()));
                }
                continue;
            }
            ServerPlayer owner = siege.owner() == null ? null : server.getPlayerList().getPlayer(siege.owner());
            boolean ownerNear = owner != null && owner.isAlive() && !owner.isSpectator()
                    && owner.level() == level
                    && owner.distanceToSqr(siege.center().getX() + 0.5, siege.center().getY() + 0.5,
                    siege.center().getZ() + 0.5) <= (VILLAGE_RADIUS + 32) * (VILLAGE_RADIUS + 32);
            if (ownerNear) {
                siege.clearIdle();
            } else {
                siege.addIdle(20);
            }
            if (siege.idleTicks() >= SIEGE_ABORT_TICKS) {
                for (UUID id : siege.scavengers()) {
                    Entity entity = level.getEntity(id);
                    if (entity instanceof ScavengerEntity scavenger && scavenger.isAlive()) {
                        scavenger.discard();
                    }
                }
                iterator.remove();
                FAIL_COOLDOWN.put(villageKey(siege.dimension(), siege.center()), now + FAIL_COOLDOWN_TICKS);
                state.setDirty();
                if (owner != null) {
                    owner.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_garrison_failed")
                            .withStyle(ChatFormatting.RED));
                }
            }
        }
    }

    /** 驻防村庄补兵：附近有玩家（区块还加载着）才数，少于 6 名 UN 士兵就补到 6 名。 */
    private static void maintainGarrisons(MinecraftServer server, State state) {
        for (Garrison garrison : state.garrisons) {
            ServerLevel level = levelOf(server, garrison.dimension());
            if (level == null || playersNear(level, garrison.center(), 128).isEmpty()) {
                continue;
            }
            int living = countSoldiers(level, garrison.center());
            if (living < GARRISON_MIN) {
                spawnGarrisonSoldiers(level, garrison.center(), GARRISON_MIN - living);
            }
        }
    }

    /** 戴着身份牌的玩家：友好方效果、村庄驻防 / 触发进攻、发 HUD 状态。 */
    private static void tickPlayer(ServerLevel level, State state, ServerPlayer player, long now) {
        if (!UnMissionBadgeItem.isWorn(player)) {
            return;
        }
        makeVillagersFriendly(level, player, now);
        calmGolems(level, player);
        BlockPos center = findVillageCenter(level, player.blockPosition());
        if (center == null) {
            return;
        }
        if (garrisonNear(level, center, 32) != null) {
            sendStatus(player, statusGarrison(level, center));
            return;
        }
        Siege siege = siegeNear(state, level, center);
        if (siege != null) {
            sendStatus(player, statusSiege(siege, level));
            return;
        }
        Long cooldown = FAIL_COOLDOWN.get(villageKey(dimensionKey(level), center));
        if (cooldown != null && now < cooldown) {
            return;
        }
        startSiege(level, state, player, center);
    }

    // ------------------------------------------------------------ 触发与驻防

    /** 在村庄外围刷 4~6 名拾荒者扑向村庄，并记下这次进攻。 */
    private static void startSiege(ServerLevel level, State state, ServerPlayer player, BlockPos center) {
        RandomSource random = level.getRandom();
        int count = random.nextIntBetweenInclusive(SIEGE_MIN_SCAVENGERS, SIEGE_MAX_SCAVENGERS);
        List<UUID> spawned = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            BlockPos pos = randomSpot(level, center, OUTSKIRT_MIN, OUTSKIRT_MAX, random);
            ScavengerEntity scavenger = ScavengerRegistry.SCAVENGER.create(level, EntitySpawnReason.EVENT);
            if (scavenger == null) {
                continue;
            }
            scavenger.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                    random.nextFloat() * 360.0F, 0.0F);
            scavenger.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
            scavenger.setPersistenceRequired();
            // 记下要扑的村庄：这批拾荒者没敌人时会自己往村子中心推进（见 ScavengerSiegeGoal）
            scavenger.setSiegeCenter(center);
            if (level.addFreshEntity(scavenger)) {
                spawned.add(scavenger.getUUID());
            }
        }
        if (spawned.isEmpty()) {
            return;
        }
        Siege siege = new Siege(dimensionKey(level), center, player.getUUID(), spawned, spawned.size(), 0);
        state.sieges.add(siege);
        state.setDirty();
        player.sendSystemMessage(Component.translatable("message.alpha_secure_case.un_garrison_started", spawned.size())
                .withStyle(ChatFormatting.GOLD));
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_garrison_started", spawned.size())
                .withStyle(ChatFormatting.GOLD));
        level.playSound(null, center, SoundEvents.BELL_RESONATE, SoundSource.NEUTRAL, 1.0F, 0.8F);
        for (ServerPlayer nearby : playersNear(level, center, VILLAGE_RADIUS)) {
            sendStatus(nearby, statusSiege(siege, level));
        }
    }

    /**
     * 进攻的拾荒者被打死：把它从这场进攻的名单里划掉（{@link ScavengerEntity#die} 调）。
     *
     * <p>不划掉的话，尸体被清掉之后 {@code level.getEntity} 就查不到它了，
     * 会被当成"区块没加载"一直挂着，最后一只倒下时进度条就永远差那么一格。
     * 下一步的 {@link #advanceSieges} 会把名单已空的那场进攻判成击退成功。</p>
     */
    public static void onSiegeScavengerSlain(ServerLevel level, UUID scavengerId) {
        MinecraftServer server = level.getServer();
        if (server == null) {
            return;
        }
        State state = state(server);
        String dimension = dimensionKey(level);
        boolean changed = false;
        for (Siege siege : state.sieges) {
            if (siege.dimension().equals(dimension) && siege.removeScavenger(scavengerId)) {
                changed = true;
            }
        }
        if (changed) {
            state.setDirty();
        }
    }

    /** 把村庄登记成 UN 驻防村庄，并把驻军补到下限。 */
    private static void establishGarrison(ServerLevel level, State state, BlockPos center) {
        if (garrisonNear(level, center, 32) == null) {
            state.garrisons.add(new Garrison(dimensionKey(level), center));
            state.setDirty();
            publish(state);
        }
        spawnGarrisonSoldiers(level, center, GARRISON_MIN - countSoldiers(level, center));
        LOGGER.info("UN garrison established at {} in {}", center, dimensionKey(level));
    }

    /** 在村子周围补刷 count 名 UN 士兵：留档不消失，住够了就守在村里。 */
    private static void spawnGarrisonSoldiers(ServerLevel level, BlockPos center, int count) {
        if (count <= 0) {
            return;
        }
        int room = Math.max(0, GARRISON_MAX - countSoldiers(level, center));
        int toSpawn = Math.min(count, room);
        RandomSource random = level.getRandom();
        for (int index = 0; index < toSpawn; index++) {
            BlockPos pos = randomSpot(level, center, 4, 20, random);
            UnSoldierEntity soldier = UnSoldierRegistry.UN_SOLDIER.create(level, EntitySpawnReason.EVENT);
            if (soldier == null) {
                continue;
            }
            soldier.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5,
                    random.nextFloat() * 360.0F, 0.0F);
            soldier.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.EVENT, null);
            soldier.setPersistenceRequired();
            level.addFreshEntity(soldier);
        }
    }

    // ------------------------------------------------------------ 村庄识别

    /**
     * 玩家脚边的村庄中心：优先找钟（村庄会议点 POI），没有钟就按 48 格内至少 2 个村民的中心算。
     * 找不到返回 null。
     */
    public static BlockPos findVillageCenter(ServerLevel level, BlockPos near) {
        Garrison garrison = garrisonNear(level, near, VILLAGE_RADIUS);
        if (garrison != null) {
            return garrison.center();
        }
        Optional<BlockPos> meeting = level.getPoiManager().findClosest(
                holder -> holder.is(PoiTypes.MEETING), near, VILLAGE_RADIUS, PoiManager.Occupancy.ANY);
        if (meeting.isPresent()) {
            return meeting.get();
        }
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class,
                new AABB(near.getX() - 48, near.getY() - 24, near.getZ() - 48,
                        near.getX() + 48, near.getY() + 24, near.getZ() + 48),
                villager -> villager.isAlive());
        if (villagers.size() < 2) {
            return null;
        }
        long sumX = 0;
        long sumY = 0;
        long sumZ = 0;
        for (Villager villager : villagers) {
            sumX += villager.getX();
            sumY += villager.getY();
            sumZ += villager.getZ();
        }
        int size = villagers.size();
        return new BlockPos((int) (sumX / size), (int) (sumY / size), (int) (sumZ / size));
    }

    /** 在村子外围 / 村内随机找一个落脚点（贴地面高度）。 */
    private static BlockPos randomSpot(ServerLevel level, BlockPos center, int minRadius, int maxRadius,
                                       RandomSource random) {
        double angle = random.nextDouble() * Math.PI * 2.0;
        int distance = minRadius + random.nextInt(maxRadius - minRadius + 1);
        int x = center.getX() + (int) Math.round(Math.cos(angle) * distance);
        int z = center.getZ() + (int) Math.round(Math.sin(angle) * distance);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        return new BlockPos(x, y, z);
    }

    // ------------------------------------------------------------ 友好方效果

    /** 戴身份牌的玩家在村里：村民好感加满（交易折扣），不用玩家自己慢慢刷。 */
    private static void makeVillagersFriendly(ServerLevel level, ServerPlayer player, long now) {
        Long last = LAST_GOSSIP.get(player.getUUID());
        if (last != null && now - last < GOSSIP_INTERVAL_TICKS) {
            return;
        }
        LAST_GOSSIP.put(player.getUUID(), now);
        List<Villager> villagers = level.getEntitiesOfClass(Villager.class,
                player.getBoundingBox().inflate(48.0),
                villager -> villager.isAlive()
                        && villager.getPlayerReputation(player) < VILLAGER_REPUTATION_TARGET);
        for (Villager villager : villagers) {
            villager.getGossips().add(player.getUUID(), GossipType.MAJOR_POSITIVE, 20);
        }
    }

    /** 戴身份牌的玩家身边：铁傀儡不把他当敌人（别的玩家照样管）。 */
    private static void calmGolems(ServerLevel level, ServerPlayer player) {
        List<IronGolem> golems = level.getEntitiesOfClass(IronGolem.class,
                player.getBoundingBox().inflate(32.0),
                golem -> golem.isAlive() && golem.isAngryAt(player, level));
        for (IronGolem golem : golems) {
            golem.stopBeingAngry();
            if (golem.getTarget() == player) {
                golem.setTarget(null);
            }
        }
    }

    // ------------------------------------------------------------ 状态打包与发包

    /** 进攻中的进度快照：进度只按真正倒下的算，区块没加载而查不到的算还在。 */
    private static Status statusSiege(Siege siege, ServerLevel level) {
        int alive = countAliveScavengers(level, siege);
        int remaining = Math.min(siege.total(), alive + countMissingScavengers(level, siege));
        int total = Math.max(1, siege.total());
        return new Status(STATE_SIEGE, (float) (total - remaining) / total, remaining, total,
                countSoldiers(level, siege.center()));
    }

    /** 驻防村庄的快照：进度条是满的，副标题显示驻军人数。 */
    private static Status statusGarrison(ServerLevel level, BlockPos center) {
        return new Status(STATE_GARRISON, 1.0F, 0, 0, countSoldiers(level, center));
    }

    private static void sendStatus(ServerPlayer player, Status status) {
        if (player != null && ServerPlayNetworking.canSend(player, Status.TYPE)) {
            ServerPlayNetworking.send(player, status);
        }
    }

    /** 服务端发给客户端的 HUD 状态：进度条上的那一份数据。 */
    public record Status(int state, float progress, int scavengers, int total, int soldiers)
            implements CustomPacketPayload {
        public static final Type<Status> TYPE = new Type<>(ModRegistry.id("un_garrison_status"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Status> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Status::state,
                ByteBufCodecs.FLOAT, Status::progress,
                ByteBufCodecs.VAR_INT, Status::scavengers,
                ByteBufCodecs.VAR_INT, Status::total,
                ByteBufCodecs.VAR_INT, Status::soldiers,
                Status::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    // ------------------------------------------------------------ 小工具

    private static int countAliveScavengers(ServerLevel level, Siege siege) {
        int alive = 0;
        for (UUID id : siege.scavengers()) {
            Entity entity = level.getEntity(id);
            if (entity instanceof ScavengerEntity scavenger && scavenger.isAlive()) {
                alive++;
            }
        }
        return alive;
    }

    /** 进攻名单里查不到的拾荒者数量（区块没加载时 level.getEntity 会返回 null）。 */
    private static int countMissingScavengers(ServerLevel level, Siege siege) {
        int missing = 0;
        for (UUID id : siege.scavengers()) {
            if (level.getEntity(id) == null) {
                missing++;
            }
        }
        return missing;
    }

    private static int countSoldiers(ServerLevel level, BlockPos center) {
        List<UnSoldierEntity> soldiers = level.getEntitiesOfClass(UnSoldierEntity.class, box(center, GARRISON_RADIUS),
                soldier -> soldier.isAlive());
        return soldiers.size();
    }

    private static AABB box(BlockPos center, int radius) {
        return new AABB(center.getX() - radius, center.getY() - radius, center.getZ() - radius,
                center.getX() + radius, center.getY() + radius, center.getZ() + radius);
    }

    private static List<ServerPlayer> playersNear(ServerLevel level, BlockPos center, int radius) {
        List<ServerPlayer> result = new ArrayList<>();
        for (Object object : level.players()) {
            if (object instanceof ServerPlayer player && player.isAlive()
                    && horizontalDistance(player.blockPosition(), center) <= radius) {
                result.add(player);
            }
        }
        return result;
    }

    private static double horizontalDistance(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static String dimensionKey(ServerLevel level) {
        return level.dimension().identifier().toString();
    }

    private static String villageKey(String dimension, BlockPos center) {
        return dimension + "|" + center.getX() + "|" + center.getY() + "|" + center.getZ();
    }

    private static ServerLevel levelOf(MinecraftServer server, String dimension) {
        for (ServerLevel level : (Iterable<ServerLevel>) server.getAllLevels()) {
            if (dimensionKey(level).equals(dimension)) {
                return level;
            }
        }
        return null;
    }

    private static Garrison garrisonNear(ServerLevel level, BlockPos pos, int radius) {
        String dimension = dimensionKey(level);
        for (Garrison garrison : cache) {
            if (garrison.dimension().equals(dimension)
                    && horizontalDistance(pos, garrison.center()) <= radius) {
                return garrison;
            }
        }
        return null;
    }

    private static Siege siegeNear(State state, ServerLevel level, BlockPos pos) {
        String dimension = dimensionKey(level);
        for (Siege siege : state.sieges) {
            if (siege.dimension().equals(dimension)
                    && horizontalDistance(pos, siege.center()) <= VILLAGE_RADIUS) {
                return siege;
            }
        }
        return null;
    }

    private static State state(MinecraftServer server) {
        return server.getDataStorage().computeIfAbsent(State.TYPE);
    }

    private static void publish(State state) {
        cache = List.copyOf(state.garrisons);
    }

    // ------------------------------------------------------------ 存档数据

    /** 一个 UN 驻防村庄：所在维度 + 村庄中心。 */
    public record Garrison(String dimension, BlockPos center) {
        public static final Codec<Garrison> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("dimension").forGetter(Garrison::dimension),
                BlockPos.CODEC.fieldOf("center").forGetter(Garrison::center)
        ).apply(instance, Garrison::new));
    }

    /** 一场进行中的进攻：维度、村庄中心、发起玩家、进攻的拾荒者 UUID、总数与静止计时。 */
    public static final class Siege {
        public static final Codec<Siege> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("dimension").forGetter(Siege::dimension),
                BlockPos.CODEC.fieldOf("center").forGetter(Siege::center),
                Codec.STRING.optionalFieldOf("owner", "").forGetter(siege ->
                        siege.owner == null ? "" : siege.owner.toString()),
                Codec.STRING.listOf().optionalFieldOf("scavengers", List.of()).forGetter(siege ->
                        siege.scavengers.stream().map(UUID::toString).toList()),
                Codec.INT.optionalFieldOf("total", 0).forGetter(Siege::total),
                Codec.INT.optionalFieldOf("idle", 0).forGetter(Siege::idleTicks)
        ).apply(instance, Siege::new));

        private final String dimension;
        private final BlockPos center;
        private final UUID owner;
        private final List<UUID> scavengers;
        private final int total;
        private int idleTicks;

        private Siege(String dimension, BlockPos center, UUID owner, List<UUID> scavengers, int total, int idleTicks) {
            this.dimension = dimension;
            this.center = center;
            this.owner = owner;
            this.scavengers = new ArrayList<>(scavengers);
            this.total = total;
            this.idleTicks = idleTicks;
        }

        /** 从存档读回时的构造器：UUID 存成字符串，读崩了就说明这个字段坏了。 */
        private Siege(String dimension, BlockPos center, String owner, List<String> scavengers, int total,
                      int idleTicks) {
            this(dimension, center, parseUuid(owner), parseUuids(scavengers), total, idleTicks);
        }

        public String dimension() {
            return this.dimension;
        }

        public BlockPos center() {
            return this.center;
        }

        public UUID owner() {
            return this.owner;
        }

        public List<UUID> scavengers() {
            return this.scavengers;
        }

        public int total() {
            return this.total;
        }

        /** 把一只已经倒下的拾荒者从名单里划掉；本来就不在名单里返回 false。 */
        private boolean removeScavenger(UUID id) {
            return this.scavengers.remove(id);
        }

        public int idleTicks() {
            return this.idleTicks;
        }

        private void addIdle(int ticks) {
            this.idleTicks += ticks;
        }

        private void clearIdle() {
            this.idleTicks = 0;
        }
    }

    /** 存在主存档里的驻防村庄列表和进行中的进攻列表。 */
    public static final class State extends SavedData {
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Garrison.CODEC.listOf().optionalFieldOf("garrisons", List.of()).forGetter(state ->
                        List.copyOf(state.garrisons)),
                Siege.CODEC.listOf().optionalFieldOf("sieges", List.of()).forGetter(state ->
                        List.copyOf(state.sieges))
        ).apply(instance, State::fromCodec));

        public static final SavedDataType<State> TYPE = new SavedDataType<>(
                ModRegistry.id("un_village_garrison"), State::new, CODEC, DataFixTypes.LEVEL);

        private final List<Garrison> garrisons = new ArrayList<>();
        private final List<Siege> sieges = new ArrayList<>();

        private State() {
        }

        private static State fromCodec(List<Garrison> garrisons, List<Siege> sieges) {
            State state = new State();
            state.garrisons.addAll(garrisons);
            state.sieges.addAll(sieges);
            return state;
        }
    }

    private static UUID parseUuid(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static List<UUID> parseUuids(List<String> texts) {
        List<UUID> result = new ArrayList<>();
        for (String text : texts) {
            UUID uuid = parseUuid(text);
            if (uuid != null) {
                result.add(uuid);
            }
        }
        return result;
    }
}
