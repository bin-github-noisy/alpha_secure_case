package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * UN 特派团身份牌：挂在脖子上的蓝底证件卡（模型来自 Upload 的
 * UN特派团身份牌_把人物.bbmodel，烘焙成网格模型）。
 *
 * <p>右键戴上，戴上后原物品从手上收进 {@link PlayerBadgeData#BADGE}；潜行 + 空手右键摘下来。
 * 戴在身上有两条效果：</p>
 * <ul>
 *   <li>UN 部队把你当成自己人：UN 士兵不主动打你、你先动手它们也不还手；
 *       UN 驻防村庄里的 UN 士兵和铁傀儡同样对你保持友好。</li>
 *   <li>戴着它走进还没驻防的村庄会触发驻防战：村庄外围扑来 4~6 名拾荒者，
 *       HUD 上出现【联合国部队驻扎中】进度条；把拾荒者打退后村庄变成 UN 驻防村庄，
 *       常驻 6~10 名 UN 士兵，村庄周围 5 个区块不再刷新拾荒者（见 {@link UnVillageGarrison}）。</li>
 * </ul>
 */
public class UnMissionBadgeItem extends Item {
    /**
     * 戴在胸前时模型相对物品模型的缩放。
     *
     * <p>模型按最长边归一化到 16 像素，最长边是「挂绳 + 证件卡」的整高，
     * 卡面只占其中约一半。取 0.62 让整串挂绳约 0.62 方块高（从脖子挂到胸口下缘），
     * 卡面约 0.23 宽、0.3 高，正好压在胸甲正面。</p>
     */
    public static final float WORN_SCALE = 0.62F;
    /** 佩戴模型中心相对躯干的位置（方块，肩线为 0、y 向下，胸前为 -z）。 */
    public static final float WORN_CENTER_X = 0.0F;
    public static final float WORN_CENTER_Y = 0.40F;
    public static final float WORN_CENTER_Z = -0.165F;

    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ModRegistry.id("un_mission_badge"));
    public static final UnMissionBadgeItem INSTANCE = Registry.register(
            BuiltInRegistries.ITEM, KEY,
            new UnMissionBadgeItem(new Item.Properties().stacksTo(1).rarity(Rarity.RARE).setId(KEY)));

    public UnMissionBadgeItem(Properties properties) {
        super(properties);
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }

    // ------------------------------------------------------------ 佩戴判定

    /** 这名玩家身上是不是戴着 UN 特派团身份牌。 */
    public static boolean isWorn(Player player) {
        return PlayerBadgeData.isWorn(player);
    }

    /** 这个生物是不是戴着身份牌的玩家（UN 士兵、铁傀儡判定友好方用）。 */
    public static boolean isWorn(LivingEntity entity) {
        return entity instanceof Player player && PlayerBadgeData.isWorn(player);
    }

    // ------------------------------------------------------------ 戴上 / 摘下

    /**
     * 把手上这块身份牌戴到脖子上：物品从手里收走，存进玩家附件。
     *
     * @return 戴上了返回 true；已经戴着另一块时只提示一句、不重复戴
     */
    public static boolean wear(ServerLevel level, Player player, InteractionHand hand, ItemStack stack) {
        if (PlayerBadgeData.isWorn(player)) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_mission_badge_already")
                    .withStyle(ChatFormatting.GRAY));
            return false;
        }
        PlayerBadgeData.setBadge(player, stack.copy());
        player.setItemInHand(hand, ItemStack.EMPTY);
        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                SoundSource.PLAYERS, 0.8F, 1.2F);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_mission_badge_worn")
                .withStyle(ChatFormatting.AQUA));
        return true;
    }

    /** 把戴着的身份牌摘下来放回背包（背包满了就掉在脚边），返回摘下来的物品。 */
    public static ItemStack remove(ServerLevel level, Player player) {
        if (!PlayerBadgeData.isWorn(player)) {
            return ItemStack.EMPTY;
        }
        ItemStack badge = PlayerBadgeData.getBadge(player);
        PlayerBadgeData.setBadge(player, ItemStack.EMPTY);
        ItemStack given = badge.copy();
        if (!player.getInventory().add(given)) {
            player.spawnAtLocation(level, given);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(),
                SoundSource.PLAYERS, 0.7F, 0.9F);
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.un_mission_badge_removed")
                .withStyle(ChatFormatting.GRAY));
        return badge;
    }

    // ------------------------------------------------------------ 交互与提示

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(stack.getItem() instanceof UnMissionBadgeItem)) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            wear(serverLevel, player, hand, stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_mission_badge_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_mission_badge_effect")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_mission_badge_village")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_mission_badge_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
