package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 仪式圈的交互路由：右键圈内地面/圈方块即视为对圈操作。 */
public final class RitualEvents {
    private RitualEvents() {
    }

    public static void init() {
        UseBlockCallback.EVENT.register((player, level, hand, hitResult) -> {
            InteractionHand usedHand = effectiveHand(player, hand);
            ItemStack held = player.getItemInHand(usedHand);
            // 潜行且手持物品时不拦截，方便玩家在圈内正常放置方块、使用物品。
            if (player.isSecondaryUseActive() && !held.isEmpty()) {
                return InteractionResult.PASS;
            }
            BlockPos circlePos = findCircle(level, hitResult.getBlockPos());
            if (circlePos == null) {
                return InteractionResult.PASS;
            }
            // 手持粉笔时不拦截：交给 BloodChalkItem 判断是画新圈还是提示已有仪式圈。
            if (!held.isEmpty() && held.getItem() == RitualRegistry.BLOOD_CHALK) {
                return InteractionResult.PASS;
            }
            return interact(level, circlePos, player, usedHand);
        });
    }

    /** 主手为空但副手拿着物品时，以副手为准（空手激活只在双手都空时触发）。 */
    private static InteractionHand effectiveHand(Player player, InteractionHand hand) {
        if (!player.getItemInHand(hand).isEmpty()) {
            return hand;
        }
        InteractionHand other = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        return player.getItemInHand(other).isEmpty() ? hand : other;
    }

    /** 找到被点击位置所属的仪式圈主方块（0 号象限）；不在圈内时返回 null。 */
    public static BlockPos findCircle(Level level, BlockPos clicked) {
        BlockState clickedState = level.getBlockState(clicked);
        if (clickedState.is(RitualRegistry.RITUAL_CIRCLE)) {
            return RitualCircleBlock.masterOf(clicked, clickedState.getValue(RitualCircleBlock.QUADRANT));
        }
        int circleY = clicked.getY() + 1;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos candidate = new BlockPos(clicked.getX() + dx, circleY, clicked.getZ() + dz);
                BlockState state = level.getBlockState(candidate);
                if (!state.is(RitualRegistry.RITUAL_CIRCLE)) {
                    continue;
                }
                int quadrant = state.getValue(RitualCircleBlock.QUADRANT);
                BlockPos center = RitualCircleBlock.centerOf(candidate, quadrant);
                if (Math.abs(clicked.getX() - center.getX()) <= 2
                        && Math.abs(clicked.getZ() - center.getZ()) <= 2) {
                    return RitualCircleBlock.masterOf(candidate, quadrant);
                }
            }
        }
        return null;
    }

    /** 在 center 所在高度、以 center 为中心 ±3 格范围内是否已有仪式圈；用于避免重复画圈。 */
    public static BlockPos findCircleInArea(Level level, BlockPos center) {
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos candidate = new BlockPos(center.getX() + dx, center.getY(), center.getZ() + dz);
                if (level.getBlockState(candidate).is(RitualRegistry.RITUAL_CIRCLE)) {
                    return candidate;
                }
            }
        }
        return null;
    }

    public static InteractionResult interact(Level level, BlockPos masterPos, Player player, InteractionHand hand) {
        InteractionHand usedHand = effectiveHand(player, hand);
        ItemStack held = player.getItemInHand(usedHand);
        if (!held.isEmpty() && held.getItem() == RitualRegistry.BLOOD_CHALK) {
            return InteractionResult.PASS;
        }
        if (player.isSecondaryUseActive() && !held.isEmpty()) {
            return InteractionResult.PASS;
        }
        if (!(level.getBlockEntity(masterPos) instanceof RitualCircleBlockEntity circle)) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        RitualLoot.prepare(serverLevel.getServer());
        BlockPos center = RitualCircleBlock.centerOf(masterPos, 0);
        if (!held.isEmpty()) {
            offer(serverLevel, center, circle, player, held);
        } else {
            activate(serverLevel, center, circle, player);
        }
        return InteractionResult.SUCCESS;
    }

    private static void offer(ServerLevel level, BlockPos pos, RitualCircleBlockEntity circle,
                              Player player, ItemStack held) {
        if (circle.isFull()) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.ritual_full")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        // 供品要写进方块实体的 NBT，太大的物品会让客户端收包时直接掉线，直接拒绝
        if (ItemNbtGuard.tooBig(held)) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.item_too_large")
                    .withStyle(ChatFormatting.RED));
            return;
        }
        ItemStack offered = held.copyWithCount(1);
        circle.addOffering(offered);
        if (!player.isCreative()) {
            held.shrink(1);
        }
        level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8F, 1.15F);
        level.sendParticles(ParticleTypes.ENCHANT,
                pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 10, 0.7, 0.05, 0.7, 0.5);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.ritual_offered",
                offered.getHoverName(), circle.offerings().size(), RitualCircleBlockEntity.MAX_OFFERINGS,
                circle.totalValue()).withStyle(ChatFormatting.DARK_RED));
    }

    private static void activate(ServerLevel level, BlockPos pos, RitualCircleBlockEntity circle, Player player) {
        List<ItemStack> offerings = List.copyOf(circle.offerings());
        if (offerings.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.ritual_empty")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        int totalValue = circle.totalValue();
        List<ItemStack> loot = RitualLoot.roll(level.getServer(), offerings, level.getRandom());
        circle.clearOfferings();

        level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.2F, 0.85F);
        level.sendParticles(ParticleTypes.FLAME,
                pos.getX() + 0.5, pos.getY() + 0.25, pos.getZ() + 0.5, 48, 1.7, 0.12, 1.7, 0.03);
        level.sendParticles(ParticleTypes.CRIT,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 32, 1.4, 0.2, 1.4, 0.15);

        StringBuilder names = new StringBuilder();
        for (int i = 0; i < loot.size(); i++) {
            ItemStack stack = loot.get(i);
            double angle = (Math.PI * 2.0 / Math.max(1, loot.size())) * i;
            double offsetX = Math.cos(angle) * 0.9;
            double offsetZ = Math.sin(angle) * 0.9;
            ItemEntity entity = new ItemEntity(level,
                    pos.getX() + 0.5 + offsetX, pos.getY() + 0.45, pos.getZ() + 0.5 + offsetZ, stack);
            entity.setDefaultPickUpDelay();
            level.addFreshEntity(entity);
            if (names.length() > 0) {
                names.append("、");
            }
            names.append(stack.getHoverName().getString());
            if (stack.getCount() > 1) {
                names.append("×").append(stack.getCount());
            }
        }
        player.sendSystemMessage(Component.translatable("message.alpha_secure_case.ritual_summoned",
                totalValue, names.toString()).withStyle(ChatFormatting.DARK_RED));
    }
}
