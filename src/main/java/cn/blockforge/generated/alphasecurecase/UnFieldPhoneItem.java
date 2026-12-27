package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * UN 军用呼号电话：拿它右键红石块（或副手拿着红石块右键）充满 5 次呼叫。
 *
 * <p>每用一次扣 1 次呼叫，呼叫周围 2 区块（32 格）内的 UN 士兵：
 * 他们会在接下来的 2 分钟里跟着玩家走、替玩家还手（见 {@link UnSoldierEntity#startGuard}），
 * 玩家在那段时间里打他们也不会还手。周围没人回应时不扣次数。
 * 玩家身上拿着 DSP 无线电收发器时，UN 部队把那段信号当成敌台，呼号打不通，他们还会主动开火。</p>
 *
 * <p>剩下的呼叫次数写在物品的 CUSTOM_DATA 里，换手、收进背包再拿出来都还在，
 * 物品栏里用一条蓝色耐久条显示剩余次数。</p>
 */
public class UnFieldPhoneItem extends Item {
    /** 红石块充能后能呼叫的次数。 */
    public static final int MAX_CHARGES = 5;
    /** 一次呼叫能叫到的范围：2 区块 = 32 格。 */
    public static final double CALL_RADIUS = 32.0;
    /** 一次呼叫召来的士兵跟着玩家的时长：2 分钟 = 2400 刻。 */
    public static final int CALL_GUARD_TICKS = 2 * 60 * 20;
    /** 存盘键：剩余呼叫次数。 */
    private static final String CHARGES_TAG = "Charges";

    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ModRegistry.id("un_field_phone"));
    public static final UnFieldPhoneItem INSTANCE = Registry.register(
            BuiltInRegistries.ITEM, KEY,
            new UnFieldPhoneItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).setId(KEY)));

    public UnFieldPhoneItem(Properties properties) {
        super(properties);
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }

    // ------------------------------------------------------------ 呼叫次数读写

    /** 这件呼号电话还剩多少次呼叫。 */
    public static int charges(ItemStack stack) {
        if (stack.isEmpty() || !(stack.getItem() instanceof UnFieldPhoneItem)) {
            return 0;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? 0 : Math.clamp(data.copyTag().getIntOr(CHARGES_TAG, 0), 0, MAX_CHARGES);
    }

    /** 把剩余次数写回物品，钳在 0~{@link #MAX_CHARGES}。 */
    public static void setCharges(ItemStack stack, int charges) {
        int clamped = Math.clamp(charges, 0, MAX_CHARGES);
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> {
            if (clamped <= 0) {
                tag.remove(CHARGES_TAG);
            } else {
                tag.putInt(CHARGES_TAG, clamped);
            }
        });
    }

    // ------------------------------------------------------------ 充能

    /** 接上红石块：把呼叫次数充满。已经满了就只提示一句，不重复出声。 */
    public static boolean charge(Level level, Player player, InteractionHand hand, ItemStack stack) {
        if (charges(stack) >= MAX_CHARGES) {
            if (player != null) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_full")
                        .withStyle(ChatFormatting.GRAY));
            }
            return false;
        }
        setCharges(stack, MAX_CHARGES);
        if (player == null) {
            return true;
        }
        player.setItemInHand(hand, stack);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                SoundSource.PLAYERS, 0.7F, 1.6F);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_charged",
                MAX_CHARGES).withStyle(ChatFormatting.AQUA));
        return true;
    }

    // ------------------------------------------------------------ 呼叫 UN 士兵

    /**
     * 用掉一次呼叫：把周围 2 区块内活着的 UN 士兵都召来跟着玩家。
     *
     * @return 实际响应的人数；没人回应（或者玩家身上带着 DSP 收发器被当成敌台）时返回 0，不扣次数
     */
    public static int callSoldiers(ServerLevel level, Player player, ItemStack stack) {
        if (UnSoldierEntity.isRadioCarrier(player)) {
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                    SoundSource.PLAYERS, 0.6F, 0.8F);
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_jammed")
                    .withStyle(ChatFormatting.RED));
            return 0;
        }
        AABB area = player.getBoundingBox().inflate(CALL_RADIUS);
        List<UnSoldierEntity> responders = level.getEntitiesOfClass(UnSoldierEntity.class, area,
                soldier -> soldier.isAlive());
        if (responders.isEmpty()) {
            level.playSound(null, player.blockPosition(), SoundEvents.BEACON_DEACTIVATE,
                    SoundSource.PLAYERS, 0.5F, 1.1F);
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_no_answer")
                    .withStyle(ChatFormatting.GRAY));
            return 0;
        }
        for (UnSoldierEntity soldier : responders) {
            soldier.startGuard(player);
        }
        setCharges(stack, charges(stack) - 1);
        level.playSound(null, player.blockPosition(), SoundEvents.BEACON_POWER_SELECT,
                SoundSource.PLAYERS, 0.8F, 1.3F);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_called",
                responders.size()).withStyle(ChatFormatting.AQUA));
        return responders.size();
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
        if (player == null || !(stack.getItem() instanceof UnFieldPhoneItem)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            charge(level, player, context.getHand(), stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof UnFieldPhoneItem)) {
            return InteractionResult.PASS;
        }
        // 副手 / 另一只手拿着红石块时，对着空气右键也算接上电源
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        boolean otherHoldsRedstone = player.getItemInHand(otherHand).is(Blocks.REDSTONE_BLOCK.asItem());
        if (otherHoldsRedstone) {
            if (!level.isClientSide()) {
                charge(level, player, hand, stack);
            }
            return InteractionResult.SUCCESS;
        }
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            if (charges(stack) <= 0) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_field_phone_empty")
                        .withStyle(ChatFormatting.GRAY));
            } else {
                callSoldiers(serverLevel, player, stack);
            }
        }
        return InteractionResult.SUCCESS;
    }

    // ------------------------------------------------------------ 提示与进度条

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_field_phone_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_field_phone_effect")
                .withStyle(ChatFormatting.AQUA));
        int charges = charges(stack);
        if (charges > 0) {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_field_phone_charges",
                    charges, MAX_CHARGES).withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_field_phone_empty")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_field_phone_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return charges(stack) > 0;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.clamp((int) Math.round(13.0 * charges(stack) / MAX_CHARGES), 1, 13);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return 0x4E7FE0;
    }
}
