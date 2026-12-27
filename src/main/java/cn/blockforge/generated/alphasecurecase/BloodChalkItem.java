package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** 血红色粉笔：右键地面画出一个 5×5 的仪式圈，每画一次消耗 1 点耐久。 */
public class BloodChalkItem extends Item {
    public BloodChalkItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.blood_chalk")
                .withStyle(ChatFormatting.DARK_RED));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        BlockPos target = context.getClickedPos().above();
        BlockState targetState = level.getBlockState(target);
        if (!targetState.isAir() && !targetState.canBeReplaced()) {
            return InteractionResult.PASS;
        }
        if (RitualEvents.findCircle(level, context.getClickedPos()) != null
                || RitualEvents.findCircleInArea(level, target) != null) {
            if (!level.isClientSide()) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.ritual_exists"));
            }
            return InteractionResult.SUCCESS;
        }
        // 四个象限方块（中心 ±1 格）都要能放下。
        for (int[] offset : RitualCircleBlock.QUADRANT_OFFSETS) {
            BlockState quadrantState = level.getBlockState(target.offset(offset[0], 0, offset[1]));
            if (!quadrantState.isAir() && !quadrantState.canBeReplaced()) {
                return InteractionResult.PASS;
            }
        }
        if (!level.isClientSide()) {
            for (int quadrant = 0; quadrant < RitualCircleBlock.QUADRANT_OFFSETS.length; quadrant++) {
                int[] offset = RitualCircleBlock.QUADRANT_OFFSETS[quadrant];
                BlockPos pos = target.offset(offset[0], 0, offset[1]);
                level.setBlock(pos, RitualRegistry.RITUAL_CIRCLE.defaultBlockState()
                                .setValue(RitualCircleBlock.QUADRANT, quadrant),
                        Block.UPDATE_NEIGHBORS | Block.UPDATE_CLIENTS);
            }
            level.playSound(null, target, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.9F, 1.15F);
            if (level instanceof ServerLevel serverLevel) {
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        target.getX() + 0.5, target.getY() + 0.1, target.getZ() + 0.5,
                        24, 2.0, 0.04, 2.0, 0.04);
            }
            ItemStack stack = context.getItemInHand();
            if (!player.isCreative()) {
                stack.hurtAndBreak(1, player, context.getHand());
            }
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.ritual_drawn"));
        }
        return InteractionResult.SUCCESS;
    }
}
