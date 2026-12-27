package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 防弹插板：装进 TV-115B 防弹胸挂的两个插板槽里才会生效。
 * 胸挂的护甲值与韧性完全由这两块插板叠加决定，耐久也记在插板自己身上：
 * 玩家受击时扣的是插板的耐久，插板耐久耗尽就碎裂移除，胸挂本身没有耐久。
 */
public class BallisticPlateItem extends Item {
    private final double armor;
    private final double toughness;
    private final int level;
    private final boolean resistance;
    private final String tooltipPrefix;

    public BallisticPlateItem(Properties properties, double armor, double toughness, int level,
                              boolean resistance, String tooltipPrefix) {
        super(properties);
        this.armor = armor;
        this.toughness = toughness;
        this.level = level;
        this.resistance = resistance;
        this.tooltipPrefix = tooltipPrefix;
    }

    public double armor() {
        return this.armor;
    }

    public double toughness() {
        return this.toughness;
    }

    /** 插板等级，和胸挂 tier 一起换算抗性提升与保护的档位。 */
    public int level() {
        return this.level;
    }

    /** 装进胸挂后是否参与抗性提升的换算。 */
    public boolean resistance() {
        return this.resistance;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.plate_level", this.level)
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.plate_stats",
                        format(armor), format(toughness))
                .withStyle(ChatFormatting.BLUE));
        tooltip.accept(Component.translatable(this.resistance
                        ? "tooltip.alpha_secure_case.plate_resistance_on"
                        : "tooltip.alpha_secure_case.plate_resistance_off")
                .withStyle(ChatFormatting.RED));
        int maxDamage = Math.max(1, stack.getMaxDamage());
        int remaining = Math.max(0, maxDamage - stack.getDamageValue());
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.plate_durability", remaining, maxDamage)
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.plate_usage")
                .withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 1e-6) {
            return Integer.toString((int) Math.rint(value));
        }
        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }
}
