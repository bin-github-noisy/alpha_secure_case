package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * 野外生成开关：拿在手上右键就能开 / 关拾荒者的自然生成，潜行 + 右键切 UN 士兵。
 *
 * <p>它只是 {@link SpawnSwitch} 那两份状态的一个游戏内按钮，和
 * {@code /alphasecure spawn ...} 命令改的是同一份开关；关掉只停自然刷怪，
 * 刷怪蛋、刷怪笼和命令生成照旧。</p>
 */
public class SpawnSwitchItem extends Item {
    public static final ResourceKey<Item> KEY = ResourceKey.create(
            Registries.ITEM, ModRegistry.id("spawn_switch"));
    public static final SpawnSwitchItem INSTANCE = Registry.register(
            BuiltInRegistries.ITEM, KEY,
            new SpawnSwitchItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON).setId(KEY)));

    public SpawnSwitchItem(Properties properties) {
        super(properties);
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof SpawnSwitchItem)) {
            return InteractionResult.PASS;
        }
        if (!(level instanceof ServerLevel serverLevel)) {
            return InteractionResult.SUCCESS;
        }
        MinecraftServer server = serverLevel.getServer();
        boolean unSoldier = player.isShiftKeyDown();
        boolean enabled = unSoldier
                ? SpawnSwitch.toggleUnSoldier(server)
                : SpawnSwitch.toggleScavenger(server);
        String messageKey = unSoldier
                ? "message.alpha_secure_case.spawn_switch_un_soldier"
                : "message.alpha_secure_case.spawn_switch_scavenger";
        player.sendOverlayMessage(Component.translatable(messageKey, SpawnSwitch.stateText(enabled))
                .withStyle(ChatFormatting.AQUA));
        level.playSound(null, player.blockPosition(), SoundEvents.LEVER_CLICK,
                SoundSource.PLAYERS, 0.6F, enabled ? 1.2F : 0.8F);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.spawn_switch_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.spawn_switch_un")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.spawn_switch_note")
                .withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.spawn_switch_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
