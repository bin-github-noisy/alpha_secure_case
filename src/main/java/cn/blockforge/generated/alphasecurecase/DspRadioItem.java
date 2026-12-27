package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/**
 * Digital Secure DSP 无线电收发器：拿在手上右键红石块（或副手拿着红石块右键）激活 10 分钟。
 *
 * <p>激活期间只要把它拿在主手或副手，拾荒者就把它主人当自己人，不会把这名玩家当作目标
 * （见 {@link ScavengerEntity}）。激活的截止时间写在物品的 CUSTOM_DATA 里：换手、放进背包
 * 再拿出来时间都照样走，退出存档再进来激活也还在。物品栏里会用一条青色耐久条显示剩余信号时长。</p>
 *
 * <p>反过来说，UN 部队把这段信号认成敌台：只要玩家主手或副手拿着它（不论激活与否），
 * 附近的 UN 士兵就会主动攻击这名玩家（见 {@link UnSoldierEntity#isRadioCarrier}）。</p>
 */
public class DspRadioItem extends Item {
    /** 一次激活持续的时间：10 分钟 = 12000 刻。 */
    public static final int ACTIVE_TICKS = 10 * 60 * 20;
    /** 存盘键：激活截止时的世界游戏刻。 */
    private static final String ACTIVE_UNTIL_TAG = "ActiveUntil";
    /** 存盘键：缓存给客户端显示用的剩余刻数（服务端每秒刷一次）。 */
    private static final String REMAINING_TAG = "RemainingTicks";

    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ModRegistry.id("dsp_radio"));
    public static final DspRadioItem INSTANCE = Registry.register(
            BuiltInRegistries.ITEM, KEY,
            new DspRadioItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).setId(KEY)));

    public DspRadioItem(Properties properties) {
        super(properties);
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }

    // ------------------------------------------------------------ 激活状态读写

    /** 这件收发器当前是否处于激活时间内。 */
    public static boolean isActive(ItemStack stack, long gameTime) {
        return !stack.isEmpty() && stack.getItem() instanceof DspRadioItem
                && activeUntil(stack) > gameTime;
    }

    /** 激活截止时的世界游戏刻，没激活过是 0。 */
    private static long activeUntil(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0L : data.copyTag().getLongOr(ACTIVE_UNTIL_TAG, 0L);
    }

    /** 缓存的剩余激活刻数，给物品栏提示和进度条显示用。 */
    public static int remainingTicks(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.max(0, data.copyTag().getIntOr(REMAINING_TAG, 0));
    }

    /**
     * 玩家此刻是不是被收发器护着：主手或副手拿着已激活的收发器就算。
     * 拾荒者的目标筛选和攻击判断都问这里；但玩家先动手打了拾荒者后，
     * 记仇期间拾荒者不再受这层保护（见 ScavengerEntity#isProtectedTarget），照打不误。
     */
    public static boolean isProtected(Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()) {
            return false;
        }
        long now = player.level().getGameTime();
        return isActive(player.getMainHandItem(), now) || isActive(player.getOffhandItem(), now);
    }

    /** 把收发器激活满 10 分钟（已激活时重新计时）。 */
    public static void activate(Level level, Player player, InteractionHand hand, ItemStack stack) {
        long until = level.getGameTime() + ACTIVE_TICKS;
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            tag.putLong(ACTIVE_UNTIL_TAG, until);
            tag.putInt(REMAINING_TAG, ACTIVE_TICKS);
        });
        if (player == null) {
            return;
        }
        player.setItemInHand(hand, stack);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.7F, 1.5F);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.dsp_activated",
                durationText(ACTIVE_TICKS)).withStyle(ChatFormatting.AQUA));
    }

    /** 服务端每秒扫一遍玩家身上已激活的收发器：刷新剩余时间显示，到点自动收掉并提醒。 */
    public static void tickPlayer(ServerPlayer player) {
        Level level = player.level();
        long now = level.getGameTime();
        // 每 20 刻刷一次；不同玩家按实体编号错开
        if ((now + player.getId()) % 20 != 0) {
            return;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!(stack.getItem() instanceof DspRadioItem)) {
                continue;
            }
            CustomData data = stack.get(DataComponents.CUSTOM_DATA);
            if (data == null) {
                continue;
            }
            long until = data.copyTag().getLongOr(ACTIVE_UNTIL_TAG, 0L);
            if (until <= 0L) {
                continue;
            }
            long remainingLong = until - now;
            if (remainingLong <= 0L) {
                ItemStack updated = stack.copy();
                CustomData.update(DataComponents.CUSTOM_DATA, updated, tag -> {
                    tag.remove(ACTIVE_UNTIL_TAG);
                    tag.remove(REMAINING_TAG);
                });
                inventory.setItem(slot, updated);
                boolean held = slot == inventory.getSelectedSlot() || slot == Inventory.SLOT_OFFHAND;
                if (held) {
                    player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.dsp_expired")
                            .withStyle(ChatFormatting.RED));
                    level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                            SoundSource.PLAYERS, 0.6F, 1.2F);
                }
                continue;
            }
            int remaining = (int) Math.min(Integer.MAX_VALUE, remainingLong);
            int stored = data.copyTag().getIntOr(REMAINING_TAG, -1);
            // 差够一秒才写回去，避免每 tick 都推一次物品同步
            if (stored == remaining || (stored >= 0 && Math.abs(stored - remaining) < 20 && remaining >= 20)) {
                continue;
            }
            ItemStack updated = stack.copy();
            CustomData.update(DataComponents.CUSTOM_DATA, updated,
                    tag -> tag.putInt(REMAINING_TAG, remaining));
            inventory.setItem(slot, updated);
        }
    }

    // ------------------------------------------------------------ 右键交互

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        if (!level.getBlockState(context.getClickedPos()).is(Blocks.REDSTONE_BLOCK)) {
            return InteractionResult.PASS;
        }
        Player player = context.getPlayer();
        ItemStack stack = context.getItemInHand();
        if (player == null || !(stack.getItem() instanceof DspRadioItem)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            activate(level, player, context.getHand(), stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof DspRadioItem)) {
            return InteractionResult.PASS;
        }
        // 副手 / 另一只手拿着红石块时，对着空气右键也算接上电源
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean otherHoldsRedstone = player.getItemInHand(otherHand).is(Blocks.REDSTONE_BLOCK.asItem());
        if (!level.isClientSide()) {
            if (otherHoldsRedstone) {
                activate(level, player, hand, stack);
            } else if (isActive(stack, level.getGameTime())) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.dsp_status",
                        durationText(remainingTicks(stack))).withStyle(ChatFormatting.AQUA));
            } else {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.dsp_hint")
                        .withStyle(ChatFormatting.GRAY));
            }
        }
        return InteractionResult.SUCCESS;
    }

    // ------------------------------------------------------------ 提示与进度条

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_effect")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_un_warning")
                .withStyle(ChatFormatting.RED));
        int remaining = remainingTicks(stack);
        if (remaining > 0) {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_active",
                    durationText(remaining)).withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_inactive")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.dsp_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return remainingTicks(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.clamp((int) Math.round(13.0 * remainingTicks(stack) / ACTIVE_TICKS), 1, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x35D6C0;
    }

    /** 把刻数写成 m:ss。 */
    public static Component durationText(int ticks) {
        int totalSeconds = Math.max(0, ticks / 20);
        return Component.literal(String.format("%d:%02d", totalSeconds / 60, totalSeconds % 60));
    }

}
