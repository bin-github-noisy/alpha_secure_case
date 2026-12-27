package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.HashedStack;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 客户端按 B 键后通知服务端打开安全箱界面。 */
public final class ModNetworking {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    private ModNetworking() {
    }

    public record OpenSecureCasePayload() implements CustomPacketPayload {
        public static final OpenSecureCasePayload INSTANCE = new OpenSecureCasePayload();
        public static final Type<OpenSecureCasePayload> TYPE = new Type<>(ModRegistry.id("open_secure_case"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenSecureCasePayload> CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * 客户端按 N 键或在背包界面里打开套在里面的背包时，通知服务端打开对应层数的背包界面。
     * path 是从身上背的背包往里的格子索引路径，空表示身上背的背包本身。
     */
    public record OpenBackpackPayload(List<Integer> path) implements CustomPacketPayload {
        public static final OpenBackpackPayload INSTANCE = new OpenBackpackPayload(List.of());
        public static final Type<OpenBackpackPayload> TYPE = new Type<>(ModRegistry.id("open_backpack"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenBackpackPayload> CODEC =
                StreamCodec.composite(
                        ByteBufCodecs.collection(ArrayList::new, ByteBufCodecs.VAR_INT), OpenBackpackPayload::path,
                        OpenBackpackPayload::new);

        public OpenBackpackPayload {
            path = List.copyOf(path);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 客户端按 V 键通知服务端打开穿在胸甲槽里的防弹胸挂界面。 */
    public record OpenChestRigPayload() implements CustomPacketPayload {
        public static final OpenChestRigPayload INSTANCE = new OpenChestRigPayload();
        public static final Type<OpenChestRigPayload> TYPE = new Type<>(ModRegistry.id("open_chest_rig"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenChestRigPayload> CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 客户端在胸挂物品轮盘里选中一格后，请求服务端使用胸挂里那一格的物品。 */
    public record UseChestRigItemPayload(int slot, HashedStack expected) implements CustomPacketPayload {
        public static final Type<UseChestRigItemPayload> TYPE =
                new Type<>(ModRegistry.id("use_chest_rig_item"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UseChestRigItemPayload> CODEC =
                StreamCodec.composite(ByteBufCodecs.VAR_INT, UseChestRigItemPayload::slot,
                        HashedStack.STREAM_CODEC, UseChestRigItemPayload::expected,
                        UseChestRigItemPayload::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(OpenSecureCasePayload.TYPE, OpenSecureCasePayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(OpenBackpackPayload.TYPE, OpenBackpackPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(OpenChestRigPayload.TYPE, OpenChestRigPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(UseChestRigItemPayload.TYPE, UseChestRigItemPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(CommRadar.Snapshot.TYPE, CommRadar.Snapshot.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(UnVillageGarrison.Status.TYPE,
                UnVillageGarrison.Status.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(OpenSecureCasePayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            try {
                SecureCaseDefinition definition = PlayerSecureCaseData.getInstalledDefinition(player);
                if (definition == null) {
                    LOGGER.warn("Ignoring open_secure_case from {}: no secure case installed", player.getScoreboardName());
                    player.sendSystemMessage(Component.translatable("message.alpha_secure_case.no_case"));
                    return;
                }
                LOGGER.info("Opening secure case menu for {} ({})", player.getScoreboardName(), definition.id());
                openMenu(player, new SecureCaseMenuProvider(definition), "secure_case");
            } catch (Throwable error) {
                LOGGER.error("Failed to open secure case menu for {}", player.getScoreboardName(), error);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(OpenBackpackPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            try {
                List<Integer> path = payload.path();
                if (path.isEmpty()) {
                    ItemStack backpack = PlayerBackpackData.getBackpack(player);
                    if (!(backpack.getItem() instanceof BackpackItem)) {
                        LOGGER.warn("Ignoring open_backpack from {}: no backpack installed", player.getScoreboardName());
                        player.sendSystemMessage(Component.translatable("message.alpha_secure_case.no_backpack"));
                        return;
                    }
                    LOGGER.info("Opening backpack menu for {} (layer 1)", player.getScoreboardName());
                    openMenu(player, new BackpackMenuProvider(backpack, List.of()), "backpack");
                    return;
                }
                // 套包最多 3 层：身上背的算第 1 层，所以路径长度最多 2
                if (path.size() + 1 > BackpackItem.MAX_NESTING_DEPTH) {
                    LOGGER.warn("Ignoring open_backpack from {}: path too deep {}", player.getScoreboardName(), path);
                    player.sendSystemMessage(Component.translatable("message.alpha_secure_case.backpack_too_deep"));
                    return;
                }
                ItemStack nested = BackpackContainer.resolve(PlayerBackpackData.getBackpack(player), path);
                if (!(nested.getItem() instanceof BackpackItem)) {
                    LOGGER.warn("Ignoring open_backpack from {}: nested backpack missing at {}", player.getScoreboardName(), path);
                    player.sendSystemMessage(Component.translatable("message.alpha_secure_case.backpack_gone"));
                    return;
                }
                LOGGER.info("Opening nested backpack menu for {} at layer {}", player.getScoreboardName(), path.size() + 1);
                openMenu(player, new BackpackMenuProvider(nested, path), "backpack");
            } catch (Throwable error) {
                LOGGER.error("Failed to open backpack menu for {}", player.getScoreboardName(), error);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(OpenChestRigPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            try {
                ItemStack rig = player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
                if (!(rig.getItem() instanceof ChestRigItem rigItem)) {
                    LOGGER.warn("Ignoring open_chest_rig from {}: no chest rig worn", player.getScoreboardName());
                    player.sendSystemMessage(Component.translatable("message.alpha_secure_case.no_chest_rig"));
                    return;
                }
                LOGGER.info("Opening chest rig menu for {}", player.getScoreboardName());
                openMenu(player, new ChestRigMenuProvider(rig.getHoverName(), rigItem.compartments()), "chest_rig");
            } catch (Throwable error) {
                LOGGER.error("Failed to open chest rig menu for {}", player.getScoreboardName(), error);
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(UseChestRigItemPayload.TYPE, (payload, context) -> {
            ServerPlayer player = context.player();
            try {
                if (!ChestRigWheel.useSlot(player, payload.slot(), payload.expected())) {
                    LOGGER.debug("Ignoring use_chest_rig_item from {}: slot {} has nothing usable",
                            player.getScoreboardName(), payload.slot());
                }
            } catch (Throwable error) {
                LOGGER.error("Failed to use chest rig item for {}", player.getScoreboardName(), error);
            }
        });
    }

    /** 打开菜单并检查结果：openMenu 返回空表示服务端压根没把界面包发出去。 */
    private static void openMenu(ServerPlayer player, MenuProvider provider, String what) {
        if (player.openMenu(provider).isEmpty()) {
            LOGGER.warn("Server refused to open {} menu for {}", what, player.getScoreboardName());
        }
    }
}
