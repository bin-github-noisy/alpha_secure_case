package cn.blockforge.generated.alphasecurecase;

import java.util.Comparator;
import java.util.List;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 服务端从已加载的实体中扫描，只向佩戴者发送当前位置。 */
public final class CommRadar {
    public static final int CHUNK_RADIUS = 3;
    private static final int MAX_CONTACTS = 512;

    private CommRadar() {
    }

    public static boolean isEquipped(Player player) {
        return player.isAlive() && !player.isSpectator()
                && BackpackRegistry.isRadar(PlayerBackpackData.getBackpack(player).getItem());
    }

    public static void tick(ServerPlayer wearer) {
        ServerLevel level = wearer.level();
        // 每四刻刷新；用实体编号错开不同佩戴者的扫描时间。
        if ((level.getGameTime() + wearer.getId()) % 4 != 0
                || !isEquipped(wearer) || !ServerPlayNetworking.canSend(wearer, Snapshot.TYPE)) {
            return;
        }
        ChunkPos origin = wearer.chunkPosition();
        ChunkPos min = new ChunkPos(origin.x() - CHUNK_RADIUS, origin.z() - CHUNK_RADIUS);
        ChunkPos max = new ChunkPos(origin.x() + CHUNK_RADIUS, origin.z() + CHUNK_RADIUS);
        AABB area = new AABB(min.getMinBlockX(), level.getMinY(), min.getMinBlockZ(),
                max.getMaxBlockX() + 1, level.getMaxY() + 1, max.getMaxBlockZ() + 1);
        List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity != wearer && entity.isAlive() && !entity.isSpectator()
                        && (entity instanceof Player || entity instanceof Enemy)
                        && origin.getChessboardDistance(entity.chunkPosition()) <= CHUNK_RADIUS);
        int players = (int) targets.stream().filter(Player.class::isInstance).count();
        List<LivingEntity> nearest = targets.size() <= MAX_CONTACTS ? targets : targets.stream()
                .sorted(Comparator.<LivingEntity, Boolean>comparing(entity -> !(entity instanceof Player))
                        .thenComparingDouble(wearer::distanceToSqr))
                .limit(MAX_CONTACTS)
                .toList();
        List<Contact> dots = nearest.stream()
                .map(entity -> new Contact(entity.blockPosition(), entity instanceof Player))
                .toList();
        ServerPlayNetworking.send(wearer, new Snapshot(level.dimension(), players, targets.size() - players, dots));
    }

    public record Contact(BlockPos pos, boolean player) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Contact> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Contact::pos,
                ByteBufCodecs.BOOL, Contact::player,
                Contact::new);
    }

    public record Snapshot(ResourceKey<Level> dimension, int players, int hostiles,
                           List<Contact> contacts) implements CustomPacketPayload {
        public static final Type<Snapshot> TYPE = new Type<>(ModRegistry.id("comm_radar"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ResourceKey.streamCodec(Registries.DIMENSION), Snapshot::dimension,
                ByteBufCodecs.VAR_INT, Snapshot::players,
                ByteBufCodecs.VAR_INT, Snapshot::hostiles,
                Contact.CODEC.apply(ByteBufCodecs.list(MAX_CONTACTS)), Snapshot::contacts,
                Snapshot::new);

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }
}
