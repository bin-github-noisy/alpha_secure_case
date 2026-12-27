package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

/** 类塔科夫安全箱：尺寸由 SecureCaseDefinition 数据决定，可装入背包界面的安全箱槽位。 */
public class SecureCaseItem extends Item {
    private final SecureCaseDefinition definition;

    public SecureCaseItem(Properties properties, SecureCaseDefinition definition) {
        super(properties);
        this.definition = definition;
    }

    public SecureCaseDefinition definition() {
        return this.definition;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.capacity",
                this.definition.sizeLabel()).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.weight",
                String.format(Locale.ROOT, "%.1f", this.definition.weight()),
                String.format(Locale.ROOT, "%.1f", this.definition.speedPenalty() * 100.0))
                .withStyle(ChatFormatting.YELLOW));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.safe")
                .withStyle(ChatFormatting.GOLD));
        appendRemark(tooltip);
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.addToTooltip(context, tooltip, flag, stack);
    }

    /** 显示数据文件里配置的安全箱备注（remark_key 优先，其次 remark 文本）。 */
    private void appendRemark(Consumer<Component> tooltip) {
        String remarkKey = this.definition.remarkKey();
        if (remarkKey != null && !remarkKey.isBlank()) {
            tooltip.accept(Component.translatable(remarkKey)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
            return;
        }
        List<String> lines = this.definition.remark();
        if (lines.isEmpty()) {
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            String text = (i == 0 ? "「" : "") + lines.get(i)
                    + (i == lines.size() - 1 ? "」" : "");
            tooltip.accept(Component.literal(text)
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
    }
}
