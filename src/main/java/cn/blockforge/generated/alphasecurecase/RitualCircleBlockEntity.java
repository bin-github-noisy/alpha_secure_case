package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** 记录仪式圈里已献上的 1~5 件供品；供品在点燃仪式时结算成战利品。 */
public class RitualCircleBlockEntity extends BlockEntity {
    public static final int MAX_OFFERINGS = 5;

    private final List<ItemStack> offerings = new ArrayList<>(MAX_OFFERINGS);

    public RitualCircleBlockEntity(BlockPos pos, BlockState state) {
        super(RitualRegistry.RITUAL_CIRCLE_BLOCK_ENTITY, pos, state);
    }

    public List<ItemStack> offerings() {
        return this.offerings;
    }

    /** 当前供品的总价值（按每件物品的合成价值逐件累加）。 */
    public int totalValue() {
        int total = 0;
        for (ItemStack stack : this.offerings) {
            total += RitualLoot.stackValue(stack);
        }
        return total;
    }

    public boolean isFull() {
        return this.offerings.size() >= MAX_OFFERINGS;
    }

    public void addOffering(ItemStack stack) {
        if (stack.isEmpty() || isFull()) {
            return;
        }
        this.offerings.add(stack);
        setChanged();
        syncCharged();
    }

    public void clearOfferings() {
        if (this.offerings.isEmpty()) {
            return;
        }
        this.offerings.clear();
        setChanged();
        syncCharged();
    }

    private void syncCharged() {
        if (this.level == null || this.level.isClientSide()) {
            return;
        }
        BlockState state = getBlockState();
        if (!state.is(RitualRegistry.RITUAL_CIRCLE)) {
            return;
        }
        BlockPos center = RitualCircleBlock.centerOf(this.worldPosition, state.getValue(RitualCircleBlock.QUADRANT));
        boolean charged = !this.offerings.isEmpty();
        for (int[] offset : RitualCircleBlock.QUADRANT_OFFSETS) {
            BlockPos sibling = center.offset(offset[0], 0, offset[1]);
            BlockState siblingState = this.level.getBlockState(sibling);
            if (siblingState.is(RitualRegistry.RITUAL_CIRCLE)
                    && siblingState.getValue(RitualCircleBlock.CHARGED) != charged) {
                this.level.setBlock(sibling, siblingState.setValue(RitualCircleBlock.CHARGED, charged),
                        Block.UPDATE_NEIGHBORS | Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.store("Offerings", ItemStack.CODEC.listOf(), List.copyOf(this.offerings));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.offerings.clear();
        input.read("Offerings", ItemStack.CODEC.listOf()).ifPresent(stacks -> {
            for (ItemStack stack : stacks) {
                if (!stack.isEmpty() && this.offerings.size() < MAX_OFFERINGS) {
                    this.offerings.add(ItemNbtGuard.sanitize(stack.copy()));
                }
            }
        });
    }

    /** 供品里有大到超过物品 NBT 上限的，就地把它们压回安全大小；有改动返回 true。 */
    public boolean sanitizeOfferings() {
        boolean changed = false;
        for (int index = 0; index < this.offerings.size(); index++) {
            ItemStack stack = this.offerings.get(index);
            if (stack.isEmpty() || !ItemNbtGuard.tooBig(stack)) {
                continue;
            }
            this.offerings.set(index, ItemNbtGuard.sanitize(stack));
            changed = true;
        }
        if (changed) {
            setChanged();
        }
        return changed;
    }

    /** 仪式圈被挖掉/炸掉时，把还没结算的供品原样吐出来。 */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (this.level != null && !this.level.isClientSide() && !this.offerings.isEmpty()) {
            for (ItemStack stack : this.offerings) {
                Block.popResource(this.level, pos, stack.copy());
            }
            this.offerings.clear();
        }
    }
}
