package cn.blockforge.generated.alphasecurecase;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 野外生成热开关：游戏里随时能把拾荒者 / UN 士兵的自然生成单独关掉或重新打开，
 * 不用改配置文件，也不用重启游戏。
 *
 * <p>两种打开方式：创造页签杂项里的「野外生成开关」物品（右键切拾荒者、潜行 + 右键切 UN 士兵），
 * 或者命令 {@code /alphasecure spawn <scavenger|un_soldier|all> <on|off|toggle>}。
 * 两边改的是同一份状态，谁先改都算数。</p>
 *
 * <p>关掉之后只拦住"自然刷怪"（{@link EntitySpawnReason#NATURAL} 这类世界自己生成的来源），
 * 刷怪蛋、刷怪笼、试炼刷怪笼和 {@code /summon} 命令照旧能把它们放到世界里——
 * 想单独摆一只出来拍截图或者测枪，不需要先把开关打开。</p>
 *
 * <p>开关状态跟着存档走：关掉后写进主存档的 SavedData，退出再进还是关着的；新存档默认两个都开着。
 * 状态平时缓存在两个静态布尔上，刷怪判定直接读它，不用每只怪都去翻存档。</p>
 */
public final class SpawnSwitch {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    /** 拾荒者的自然生成是不是开着（默认开）。 */
    private static volatile boolean scavengerEnabled = true;
    /** UN 士兵的自然生成是不是开着（默认开）。 */
    private static volatile boolean unSoldierEnabled = true;

    private SpawnSwitch() {
    }

    /** 在 onInitialize 里调用一次：挂上存档加载回调和命令。 */
    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(SpawnSwitch::load);
        SpawnSwitchCommands.init();
    }

    // ------------------------------------------------------------ 查询

    public static boolean scavengerEnabled() {
        return scavengerEnabled;
    }

    public static boolean unSoldierEnabled() {
        return unSoldierEnabled;
    }

    /**
     * 这次生成是不是"自然刷怪"——世界自己随机刷出来的那种。
     * 刷怪蛋（SPAWN_ITEM_USE）、刷怪笼（SPAWNER）、命令（COMMAND）这些玩家主动放的都不算，
     * 开关关着也照放不误。
     */
    public static boolean isNaturalSpawn(EntitySpawnReason reason) {
        return reason == EntitySpawnReason.NATURAL
                || reason == EntitySpawnReason.CHUNK_GENERATION
                || reason == EntitySpawnReason.STRUCTURE
                || reason == EntitySpawnReason.PATROL;
    }

    /** 开 / 关的显示文字（绿色开启、灰色关闭）。 */
    public static Component stateText(boolean enabled) {
        return Component.translatable(enabled
                        ? "message.alpha_secure_case.spawn_switch_on"
                        : "message.alpha_secure_case.spawn_switch_off")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    // ------------------------------------------------------------ 读写

    public static void setScavenger(MinecraftServer server, boolean enabled) {
        scavengerEnabled = enabled;
        persist(server);
    }

    public static void setUnSoldier(MinecraftServer server, boolean enabled) {
        unSoldierEnabled = enabled;
        persist(server);
    }

    /** 翻转拾荒者开关，返回翻完以后是不是开着。 */
    public static boolean toggleScavenger(MinecraftServer server) {
        setScavenger(server, !scavengerEnabled);
        return scavengerEnabled;
    }

    /** 翻转 UN 士兵开关，返回翻完以后是不是开着。 */
    public static boolean toggleUnSoldier(MinecraftServer server) {
        setUnSoldier(server, !unSoldierEnabled);
        return unSoldierEnabled;
    }

    /** 进存档时把上次存下来的开关读回静态字段；新存档读到默认值（两个都开）。 */
    private static void load(MinecraftServer server) {
        State state = server.getDataStorage().computeIfAbsent(State.TYPE);
        scavengerEnabled = state.scavenger();
        unSoldierEnabled = state.unSoldier();
        LOGGER.info("Spawn switches loaded: scavenger={}, un_soldier={}",
                scavengerEnabled, unSoldierEnabled);
    }

    /** 把当前状态写回存档（markDirty 之后由存档自己的节奏落盘）。 */
    private static void persist(MinecraftServer server) {
        if (server == null) {
            return;
        }
        State state = server.getDataStorage().computeIfAbsent(State.TYPE);
        state.set(scavengerEnabled, unSoldierEnabled);
        state.setDirty();
    }

    // ------------------------------------------------------------ 存档数据

    /** 写在主存档里的两个开关，字段名和默认值都留了余地：旧存档缺字段时按"开着"读。 */
    public static final class State extends SavedData {
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("scavenger", Boolean.TRUE).forGetter(State::scavenger),
                Codec.BOOL.optionalFieldOf("un_soldier", Boolean.TRUE).forGetter(State::unSoldier)
        ).apply(instance, State::new));

        public static final SavedDataType<State> TYPE = new SavedDataType<>(
                ModRegistry.id("spawn_switch"), State::new, CODEC, DataFixTypes.LEVEL);

        private boolean scavenger = true;
        private boolean unSoldier = true;

        private State() {
        }

        private State(boolean scavenger, boolean unSoldier) {
            this.scavenger = scavenger;
            this.unSoldier = unSoldier;
        }

        public boolean scavenger() {
            return scavenger;
        }

        public boolean unSoldier() {
            return unSoldier;
        }

        private void set(boolean scavenger, boolean unSoldier) {
            this.scavenger = scavenger;
            this.unSoldier = unSoldier;
        }
    }
}
