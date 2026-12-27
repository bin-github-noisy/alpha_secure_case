package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;
import net.minecraft.world.level.Level;

/**
 * 针剂包：拿在手上右键打开，自带 3×3 储物格。
 * 只接受真正带药水效果的物品（药水、药水箭、可疑的炖菜、附带状态效果的消耗品等），
 * 以及带药水效果的武器（装填了药水箭的弩、附带药水组件的武器等）。
 * 普通的剑、斧、弓、三叉戟、重锤等不带药水效果的武器一律不能放入。
 * 它只是普通容器物品，不进入安全箱数据表，也不占用背包里的安全箱槽位。
 */
public class InjectorPouchItem extends Item {
    public static final int COLUMNS = 3;
    public static final int ROWS = 3;
    public static final int SLOTS = COLUMNS * ROWS;
    /** 额外标签：整合包可把“带药水效果的武器”（例如命中时附加效果的模组武器）加进来，默认空。 */
    private static final TagKey<Item> EXTRA_POTION_WEAPONS =
            TagKey.create(Registries.ITEM, ModRegistry.id("pouch_potion_weapons"));

    public InjectorPouchItem(Properties properties) {
        super(properties);
    }

    /** 针剂包允许放入的物品：带药水效果的物品，或有药水效果的武器；针剂包本身不能套娃。 */
    public static boolean canStore(ItemStack stack) {
        if (stack.isEmpty() || stack.getItem() instanceof InjectorPouchItem) {
            return false;
        }
        return hasPotionEffect(stack) || stack.is(EXTRA_POTION_WEAPONS);
    }

    private static boolean hasPotionEffect(ItemStack stack) {
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion != null && potion.hasEffects()) {
            return true;
        }
        SuspiciousStewEffects stew = stack.get(DataComponents.SUSPICIOUS_STEW_EFFECTS);
        if (stew != null && !stew.effects().isEmpty()) {
            return true;
        }
        Consumable consumable = stack.get(DataComponents.CONSUMABLE);
        if (consumable != null) {
            for (ConsumeEffect effect : consumable.onConsumeEffects()) {
                if (effect instanceof ApplyStatusEffectsConsumeEffect apply
                        && !apply.effects().isEmpty()) {
                    return true;
                }
            }
        }
        ChargedProjectiles charged = stack.get(DataComponents.CHARGED_PROJECTILES);
        if (charged != null && !charged.isEmpty()
                && charged.itemCopies().anyMatch(InjectorPouchItem::hasPotionEffect)) {
            return true;
        }
        return false;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide()) {
            Inventory inventory = player.getInventory();
            int slot = hand == InteractionHand.MAIN_HAND
                    ? inventory.getSelectedSlot()
                    : Inventory.SLOT_OFFHAND;
            ItemStack stack = inventory.getItem(slot);
            if (stack.getItem() instanceof InjectorPouchItem) {
                player.openMenu(new PouchMenuProvider(slot, stack.getHoverName()));
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** 自带容器内容，禁止塞进潜影盒/收纳袋等其它容器，避免套娃。 */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.pouch_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.pouch_filter")
                .withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.pouch_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.addToTooltip(context, tooltip, flag, stack);
    }
}
