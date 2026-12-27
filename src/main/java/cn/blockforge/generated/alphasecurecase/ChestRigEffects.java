package cn.blockforge.generated.alphasecurecase;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.Map;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据驱动的胸挂防护效果：按胸挂自己的 tier 和两块插板的 level 换算成
 * 「抗性提升」（原版抗性提升药水效果）与「保护」（原版保护附魔，直接写在胸挂物品上）。
 * 没装插板时不生效；插板碎裂、替换或卸下胸挂后下一 tick 立刻回到对应档位。
 * 插板数据里 resistance 为 false 的插板（前四块基础插板）不参与抗性提升，只算保护。
 *
 * 换算规则全部放在 data/alpha_secure_case/chest_rig_effect.json 里：
 * 每项效果各有权重 rig_weight / plate_weight、除数 divisor 和上下限；
 * 胸挂 tier 与插板 level 都来自各自的 JSON 数据文件，附加包改了就会跟着生效。
 */
public final class ChestRigEffects {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    private static final String CONFIG_NAME = "chest_rig_effect";
    private static final String CONFIG_PATH = "data/" + GeneratedMod.MOD_ID;

    /** 换算出的档位：resistanceLevel 是抗性提升的等级（I=1），protectionLevel 是保护附魔等级（0=不生效）。 */
    public record Levels(int resistanceLevel, int protectionLevel) {
        public boolean active() {
            return this.resistanceLevel > 0 || this.protectionLevel > 0;
        }
    }

    private static boolean loaded;
    private static int refreshTicks = 40;

    private static double resistanceRigWeight = 1.0;
    private static double resistancePlateWeight = 1.0;
    private static double resistanceDivisor = 3.0;
    private static int resistanceMinAmplifier = 0;
    private static int resistanceMaxAmplifier = 2;

    private static double protectionRigWeight = 1.0;
    private static double protectionPlateWeight = 1.0;
    private static double protectionDivisor = 2.0;
    private static int protectionMinLevel = 1;
    private static int protectionMaxLevel = 4;

    private ChestRigEffects() {
    }

    /** 在 onInitialize 里调用一次，读换算规则的数据文件。 */
    public static void init() {
        load();
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            Map<String, String> files = ModRegistry.collectJsonFiles(CONFIG_PATH);
            String json = files.get(CONFIG_NAME);
            if (json == null) {
                LOGGER.warn("未找到数据文件 {}，胸挂防护效果使用默认换算规则", CONFIG_NAME);
                return;
            }
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            refreshTicks = Math.max(5, ItemDataParse.intOf(object, "refresh_ticks", refreshTicks));
            if (object.has("resistance") && object.get("resistance").isJsonObject()) {
                JsonObject resistance = object.getAsJsonObject("resistance");
                resistanceRigWeight = ItemDataParse.doubleOf(resistance, "rig_weight", resistanceRigWeight);
                resistancePlateWeight = ItemDataParse.doubleOf(resistance, "plate_weight", resistancePlateWeight);
                resistanceDivisor = Math.max(0.0001, ItemDataParse.doubleOf(
                        resistance, "divisor", resistanceDivisor));
                resistanceMinAmplifier = Math.max(0, ItemDataParse.intOf(
                        resistance, "min_amplifier", resistanceMinAmplifier));
                resistanceMaxAmplifier = Math.max(resistanceMinAmplifier, ItemDataParse.intOf(
                        resistance, "max_amplifier", resistanceMaxAmplifier));
            }
            if (object.has("protection") && object.get("protection").isJsonObject()) {
                JsonObject protection = object.getAsJsonObject("protection");
                protectionRigWeight = ItemDataParse.doubleOf(protection, "rig_weight", protectionRigWeight);
                protectionPlateWeight = ItemDataParse.doubleOf(protection, "plate_weight", protectionPlateWeight);
                protectionDivisor = Math.max(0.0001, ItemDataParse.doubleOf(
                        protection, "divisor", protectionDivisor));
                protectionMinLevel = Math.max(0, ItemDataParse.intOf(
                        protection, "min_level", protectionMinLevel));
                protectionMaxLevel = Math.max(protectionMinLevel, ItemDataParse.intOf(
                        protection, "max_level", protectionMaxLevel));
            }
        } catch (RuntimeException e) {
            LOGGER.error("解析胸挂防护效果数据文件 {} 失败，沿用默认换算规则", CONFIG_NAME, e);
        }
    }

    /** 按胸挂等级与两块插板等级算出当前档位；不是胸挂或插板槽全空时两个等级都是 0。 */
    public static Levels compute(ItemStack rig) {
        load();
        if (!(rig.getItem() instanceof ChestRigItem)) {
            return new Levels(0, 0);
        }
        int plateLevelSum = 0;
        int resistanceLevelSum = 0;
        boolean hasPlate = false;
        boolean hasResistancePlate = false;
        NonNullList<ItemStack> slots = ChestRigItem.slotsOf(rig);
        for (int index = 0; index < ChestRigItem.PLATE_SLOTS; index++) {
            if (slots.get(index).getItem() instanceof BallisticPlateItem plate) {
                plateLevelSum += plate.level();
                hasPlate = true;
                // 数据里 resistance=false 的插板（前四块基础插板）只给护甲、韧性和保护，不参与抗性提升
                if (plate.resistance()) {
                    resistanceLevelSum += plate.level();
                    hasResistancePlate = true;
                }
            }
        }
        if (!hasPlate) {
            return new Levels(0, 0);
        }
        int tier = ChestRigItem.tierOf(rig);
        int resistanceLevel = 0;
        if (hasResistancePlate) {
            int resistanceAmplifier = clamp((int) Math.floor(
                            (tier * resistanceRigWeight + resistanceLevelSum * resistancePlateWeight)
                                    / resistanceDivisor),
                    resistanceMinAmplifier, resistanceMaxAmplifier);
            resistanceLevel = resistanceAmplifier + 1;
        }
        int protectionLevel = clamp((int) Math.floor(
                        (tier * protectionRigWeight + plateLevelSum * protectionPlateWeight)
                                / protectionDivisor),
                protectionMinLevel, protectionMaxLevel);
        return new Levels(resistanceLevel, protectionLevel);
    }

    /** 每 tick 校正一次：刷新抗性提升药水效果，并把保护附魔写到当前胸挂物品上。 */
    public static void apply(ServerPlayer player) {
        if (player == null) {
            return;
        }
        load();
        ItemStack rig = player.getItemBySlot(EquipmentSlot.CHEST);
        Levels levels = compute(rig);
        applyResistance(player, levels.resistanceLevel());
        applyProtection(player, rig, levels.protectionLevel());
    }

    private static void applyResistance(ServerPlayer player, int resistanceLevel) {
        MobEffectInstance existing = player.getEffect(MobEffects.RESISTANCE);
        if (resistanceLevel <= 0) {
            // 只清掉本模组挂上去的那一份（环境效果、不冒粒子、不显示粒子），不碰玩家自己喝的药水
            if (existing != null && existing.isAmbient() && !existing.isVisible()) {
                player.removeEffect(MobEffects.RESISTANCE);
            }
            return;
        }
        int amplifier = resistanceLevel - 1;
        boolean needsAdd = existing == null
                || existing.getAmplifier() < amplifier
                || (existing.getAmplifier() == amplifier && existing.getDuration() < refreshTicks / 2);
        if (existing != null && existing.getAmplifier() > amplifier) {
            // 玩家自己喝了更强的抗性提升，保留更强的
            return;
        }
        if (needsAdd) {
            player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, refreshTicks, amplifier,
                    true, false, true));
        }
    }

    private static void applyProtection(ServerPlayer player, ItemStack rig, int protectionLevel) {
        if (!(rig.getItem() instanceof ChestRigItem)) {
            return;
        }
        Holder<Enchantment> protection = player.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.PROTECTION);
        ItemEnchantments current = rig.getOrDefault(DataComponents.ENCHANTMENTS, ItemEnchantments.EMPTY);
        Boolean glintOverride = rig.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        boolean wantsGlintHidden = protectionLevel > 0;
        // 保护附魔只是用来承载减伤效果，胸挂上不要那层附魔紫光：
        // 附魔在的时候把 ENCHANTMENT_GLINT_OVERRIDE 钉成 false，附魔撤掉时再去掉覆盖。
        boolean glintNeedsChange = wantsGlintHidden
                ? !Boolean.FALSE.equals(glintOverride)
                : glintOverride != null;
        if (current.getLevel(protection) == protectionLevel && !glintNeedsChange) {
            return;
        }
        ItemEnchantments.Mutable mutable = new ItemEnchantments.Mutable(current);
        if (protectionLevel <= 0) {
            mutable.removeIf(holder -> holder.is(Enchantments.PROTECTION));
        } else {
            mutable.set(protection, protectionLevel);
        }
        ItemEnchantments updatedEnchantments = mutable.toImmutable();
        ItemStack updated = rig.copy();
        if (updatedEnchantments.isEmpty()) {
            updated.remove(DataComponents.ENCHANTMENTS);
        } else {
            updated.set(DataComponents.ENCHANTMENTS, updatedEnchantments);
        }
        if (wantsGlintHidden) {
            updated.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, Boolean.FALSE);
        } else {
            updated.remove(DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        }
        player.setItemSlot(EquipmentSlot.CHEST, updated);
        InstalledItemSync.pushToClient(player);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** 档位转成罗马数字显示，供提示文本使用。 */
    public static String roman(int level) {
        return switch (level) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            case 6 -> "VI";
            case 7 -> "VII";
            case 8 -> "VIII";
            case 9 -> "IX";
            case 10 -> "X";
            default -> Integer.toString(level);
        };
    }
}
