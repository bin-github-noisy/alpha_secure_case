package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 5×5 仪式圈的四个象限方块。
 *
 * <p>原版方块模型单个元素只能落在 [-16, 32] 单位（3×3 格）内，所以 5×5 的贴花由四个象限方块拼成：
 * 每个象限负责 2.5×2.5 格（40×40 单位）的地面贴花，材质 UV 各取 1/4，合起来正好是完整的 5×5。</p>
 *
 * <p>四象限的偏移：0=(-1,-1)、1=(1,-1)、2=(-1,1)、3=(1,1)，中心在四个方块交汇处；
 * 0 号象限（西北角）存放供品的 BlockEntity，是整圈的主方块。</p>
 */
public class RitualCircleBlock extends Block implements EntityBlock {
    /** 圈里是否有供品；点亮后贴图变亮、发光等级提高。 */
    public static final BooleanProperty CHARGED = BooleanProperty.create("charged");
    /** 象限编号 0..3。 */
    public static final IntegerProperty QUADRANT = IntegerProperty.create("quadrant", 0, 3);

    /** 各象限相对圈中心的偏移 (x, z)。 */
    public static final int[][] QUADRANT_OFFSETS = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};

    /** 选中/破坏范围：每个象限方块只占自己那一格的地面薄片，方便玩家把画歪的圈挖掉。 */
    private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 2.0, 16.0);

    public RitualCircleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any()
                .setValue(CHARGED, false)
                .setValue(QUADRANT, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGED, QUADRANT);
    }

    /** 由某个象限方块的位置反推圈中心。 */
    public static BlockPos centerOf(BlockPos pos, int quadrant) {
        int[] offset = QUADRANT_OFFSETS[Math.max(0, Math.min(3, quadrant))];
        return pos.offset(-offset[0], 0, -offset[1]);
    }

    /** 由某个象限方块反推主方块（0 号象限）的位置。 */
    public static BlockPos masterOf(BlockPos pos, int quadrant) {
        return centerOf(pos, quadrant).offset(QUADRANT_OFFSETS[0][0], 0, QUADRANT_OFFSETS[0][1]);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new RitualCircleBlockEntity(pos, state);
    }

    /** charged 状态切换时保留方块实体，避免供品被当成“方块被移除”而提前掉落。 */
    @Override
    protected boolean shouldChangedStateKeepBlockEntity(BlockState state) {
        return state.is(this);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                              Player player, BlockHitResult hit) {
        return RitualEvents.interact(level, masterOf(pos, state.getValue(QUADRANT)), player, InteractionHand.MAIN_HAND);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
                                          Player player, InteractionHand hand, BlockHitResult hit) {
        return RitualEvents.interact(level, masterOf(pos, state.getValue(QUADRANT)), player, hand);
    }

    /** 任意一个象限被破坏时，把另外三个象限一起收掉；主方块的供品由 BlockEntity 自己掉落。 */
    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
        if (level.getBlockState(pos).is(this)) {
            return;
        }
        BlockPos center = centerOf(pos, state.getValue(QUADRANT));
        for (int[] offset : QUADRANT_OFFSETS) {
            BlockPos sibling = center.offset(offset[0], 0, offset[1]);
            if (!sibling.equals(pos) && level.getBlockState(sibling).is(this)) {
                level.setBlock(sibling, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
                        Block.UPDATE_NEIGHBORS | Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(CHARGED) || random.nextInt(3) != 0) {
            return;
        }
        double cx = pos.getX() + 0.5 + (state.getValue(QUADRANT) % 2 == 0 ? 1.0 : -1.0);
        double cz = pos.getZ() + 0.5 + (state.getValue(QUADRANT) < 2 ? 1.0 : -1.0);
        double angle = random.nextDouble() * Math.PI * 2.0;
        double radius = 0.6 + random.nextDouble() * 1.0;
        level.addParticle(ParticleTypes.SMOKE,
                cx + Math.cos(angle) * radius,
                pos.getY() + 0.1,
                cz + Math.sin(angle) * radius,
                0.0, 0.02, 0.0);
    }
}
