package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 防弹胸挂：穿在胸甲槽里代替胸甲，同时像背包一样提供储物空间。
 * 目前有 TV-115B（3×3 储物格）、FCPC V6（3×2 + 4×2 两个储物分区）、MBSS（4×3 储物格）、
 * Stich Profi mod.2（4×3 + 2×1 两个储物分区）与 6B45 通用（4×4 储物格）五种。
 *
 * 物品内部用 minecraft:container 组件保存所有格子：
 * 索引 0、1 是两个防弹插板槽，之后依次是各个储物分区的格子。
 * 胸挂本身没有耐久（Equippable.damageOnHurt = false），护甲值与韧性完全由两块插板叠加决定，
 * 受击时消耗的是插板的耐久，插板耐久耗尽会碎裂移除，胸挂本身永远不坏。
 */
public class ChestRigItem extends Item {
    /** 两个防弹插板槽。 */
    public static final int PLATE_SLOTS = 2;
    /** 插板槽在前，储物格从索引 2 开始。 */
    public static final int STORAGE_START = PLATE_SLOTS;

    /** 一个储物分区：columns × rows 的矩形格子块。 */
    public record Compartment(int columns, int rows) {
        public Compartment {
            columns = Math.max(1, columns);
            rows = Math.max(1, rows);
        }

        public int slots() {
            return this.columns * this.rows;
        }

        public String sizeLabel() {
            return this.columns + "×" + this.rows;
        }
    }

    private final List<Compartment> compartments;
    private final String tooltipPrefix;

    public ChestRigItem(Properties properties, String tooltipPrefix, List<Compartment> compartments) {
        super(properties);
        if (compartments.isEmpty()) {
            throw new IllegalArgumentException("防弹胸挂至少需要一个储物分区");
        }
        this.compartments = List.copyOf(compartments);
        this.tooltipPrefix = tooltipPrefix;
    }

    public List<Compartment> compartments() {
        return this.compartments;
    }

    public int storageSlots() {
        int total = 0;
        for (Compartment compartment : this.compartments) {
            total += compartment.slots();
        }
        return total;
    }

    /** 插板槽 + 全部储物格的总格数。 */
    public int totalSlots() {
        return PLATE_SLOTS + storageSlots();
    }

    public String tooltipPrefix() {
        return this.tooltipPrefix;
    }

    /** 这件胸挂的数据等级 tier；不是数据驱动的胸挂时退回 1。 */
    public static int tierOf(ItemStack stack) {
        ChestRigDefinition definition = ChestRigRegistry.definitionOf(stack.getItem());
        return definition == null ? 1 : definition.tier();
    }

    /** 读成完整的格子列表，方便读插板或读写储物格。 */
    public static NonNullList<ItemStack> slotsOf(ItemStack stack) {
        int total = stack.getItem() instanceof ChestRigItem rig ? rig.totalSlots() : PLATE_SLOTS;
        NonNullList<ItemStack> slots = NonNullList.withSize(total, ItemStack.EMPTY);
        if (!stack.isEmpty()) {
            stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(slots);
        }
        return slots;
    }

    /** 把所有格子列表写回胸挂物品；全空时移除 container 组件。 */
    public static void writeSlots(ItemStack stack, NonNullList<ItemStack> slots) {
        ItemContainerContents contents = ItemContainerContents.fromItems(slots);
        if (contents.equals(ItemContainerContents.EMPTY)) {
            stack.remove(DataComponents.CONTAINER);
        } else {
            stack.set(DataComponents.CONTAINER, contents);
        }
    }

    /** 两块插板叠加出的护甲值；没有插板就是 0。 */
    public static double armorOf(ItemStack rig) {
        double total = 0.0;
        if (rig.getItem() instanceof ChestRigItem) {
            NonNullList<ItemStack> slots = slotsOf(rig);
            for (int index = 0; index < PLATE_SLOTS; index++) {
                if (slots.get(index).getItem() instanceof BallisticPlateItem plate) {
                    total += plate.armor();
                }
            }
        }
        return total;
    }

    /** 两块插板叠加出的韧性；没有插板就是 0。 */
    public static double toughnessOf(ItemStack rig) {
        double total = 0.0;
        if (rig.getItem() instanceof ChestRigItem) {
            NonNullList<ItemStack> slots = slotsOf(rig);
            for (int index = 0; index < PLATE_SLOTS; index++) {
                if (slots.get(index).getItem() instanceof BallisticPlateItem plate) {
                    total += plate.toughness();
                }
            }
        }
        return total;
    }

    public static boolean hasAnyPlate(ItemStack rig) {
        if (!(rig.getItem() instanceof ChestRigItem)) {
            return false;
        }
        NonNullList<ItemStack> slots = slotsOf(rig);
        for (int index = 0; index < PLATE_SLOTS; index++) {
            if (slots.get(index).getItem() instanceof BallisticPlateItem) {
                return true;
            }
        }
        return false;
    }

    /**
     * 受击时磨掉两块插板的耐久：耐久耗尽的插板碎裂移除并提示玩家，胸挂本身不扣耐久。
     * 没有插板或不必改动时返回原物品栈。
     */
    public static ItemStack wearPlates(ItemStack rig, int amount, ServerPlayer player) {
        if (!(rig.getItem() instanceof ChestRigItem) || amount <= 0) {
            return rig;
        }
        // 空胸挂连 container 组件都没有，直接走人，省下每次受击都拷一遍格子
        if (rig.get(DataComponents.CONTAINER) == null) {
            return rig;
        }
        NonNullList<ItemStack> slots = slotsOf(rig);
        boolean changed = false;
        for (int index = 0; index < PLATE_SLOTS; index++) {
            ItemStack plateStack = slots.get(index);
            if (!(plateStack.getItem() instanceof BallisticPlateItem)) {
                continue;
            }
            int nextDamage = plateStack.getDamageValue() + amount;
            if (nextDamage >= plateStack.getMaxDamage()) {
                slots.set(index, ItemStack.EMPTY);
                changed = true;
                if (player != null) {
                    player.sendSystemMessage(Component.translatable(
                                    "message.alpha_secure_case.plate_broken", plateStack.getHoverName())
                            .withStyle(ChatFormatting.RED));
                    player.playSound(SoundEvents.ITEM_BREAK.value(), 1.0F, 1.0F);
                }
            } else {
                ItemStack damaged = plateStack.copy();
                damaged.setDamageValue(nextDamage);
                slots.set(index, damaged);
                changed = true;
            }
        }
        if (!changed) {
            return rig;
        }
        ItemStack updated = rig.copy();
        writeSlots(updated, slots);
        return updated;
    }

    /** 胸挂本身带储物格，不能再塞进收纳袋、潜影盒之类容器，否则会套娃撑爆物品 NBT。 */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        NonNullList<ItemStack> slots = slotsOf(stack);
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_capacity")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_armor",
                        BallisticPlateItem.format(armorOf(stack)),
                        BallisticPlateItem.format(toughnessOf(stack)))
                .withStyle(ChatFormatting.BLUE));
        for (int index = 0; index < PLATE_SLOTS; index++) {
            ItemStack plateStack = slots.get(index);
            if (plateStack.getItem() instanceof BallisticPlateItem) {
                int maxDamage = Math.max(1, plateStack.getMaxDamage());
                int remaining = Math.max(0, maxDamage - plateStack.getDamageValue());
                tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_plate_filled",
                                index + 1, plateStack.getHoverName(), remaining, maxDamage)
                        .withStyle(ChatFormatting.GRAY));
            } else {
                tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_plate_empty",
                                index + 1)
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
        }
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.rig_tier", tierOf(stack))
                .withStyle(ChatFormatting.GRAY));
        ChestRigEffects.Levels levels = ChestRigEffects.compute(stack);
        if (levels.resistanceLevel() > 0) {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.rig_effects",
                            ChestRigEffects.roman(levels.resistanceLevel()),
                            ChestRigEffects.roman(levels.protectionLevel()))
                    .withStyle(ChatFormatting.GREEN));
        } else if (levels.protectionLevel() > 0) {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.rig_effects_no_resistance",
                            ChestRigEffects.roman(levels.protectionLevel()))
                    .withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.rig_effects_none")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_usage")
                .withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.rig_wheel",
                        Component.keybind("key.alpha_secure_case.open_wheel"))
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_normal")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_remark2")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .addToTooltip(context, tooltip, flag, stack);
    }
}
