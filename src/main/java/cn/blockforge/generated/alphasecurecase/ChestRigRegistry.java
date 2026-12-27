package cn.blockforge.generated.alphasecurecase;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据驱动的防弹胸挂与防弹插板注册表。
 * 插板在启动时扫描所有模组（含附加包）的 data/alpha_secure_case/plate/*.json 注册，
 * 每个 JSON 声明物品 ID、插板等级 level、护甲、韧性、耐久、稀有度与提示文本前缀；
 * 胸挂扫描 data/alpha_secure_case/chest_rig/*.json 注册，额外声明胸挂等级 tier。
 * 胸挂穿在胸甲槽里代替胸甲，设置 damageOnHurt = false 表示它本身没有耐久；
 * 护甲值与韧性不改静态属性，由 ChestRigArmor 按插板槽里的两块插板每 tick 动态挂上；
 * 抗性提升与保护由 ChestRigEffects 按 tier 与两块插板的 level 换算。
 */
public final class ChestRigRegistry {
    public static final String DATA_PATH = "data/" + GeneratedMod.MOD_ID + "/chest_rig";
    public static final String PLATE_DATA_PATH = "data/" + GeneratedMod.MOD_ID + "/plate";
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    private static final List<ChestRigDefinition> DEFINITIONS = new ArrayList<>();
    private static final Map<Identifier, ChestRigDefinition> BY_ID = new LinkedHashMap<>();
    private static final Map<Item, ChestRigDefinition> BY_ITEM = new HashMap<>();
    private static boolean loaded;

    private static final List<PlateDefinition> PLATES = new ArrayList<>();
    private static final Map<Identifier, PlateDefinition> PLATE_BY_ID = new LinkedHashMap<>();
    private static final Map<Item, PlateDefinition> PLATE_BY_ITEM = new HashMap<>();
    private static boolean platesLoaded;

    private ChestRigRegistry() {
    }

    /** 在 onInitialize 里调用一次：读数据注册插板与胸挂，并注册胸挂界面类型。 */
    public static void init() {
        loadPlates();
        load();
        ChestRigEffects.init();
        ChestRigMenu.init();
    }

    private static void loadPlates() {
        if (platesLoaded) {
            return;
        }
        platesLoaded = true;
        List<PlateDefinition> parsed = new ArrayList<>();
        for (Map.Entry<String, String> entry : ModRegistry.collectJsonFiles(PLATE_DATA_PATH).entrySet()) {
            PlateDefinition definition = parsePlate(entry.getKey(), entry.getValue());
            if (definition != null) {
                parsed.add(definition);
            }
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("No ballistic plate definitions found under " + PLATE_DATA_PATH);
        }
        parsed.sort(Comparator.comparingInt(PlateDefinition::order)
                .thenComparing(PlateDefinition::name));
        for (PlateDefinition definition : parsed) {
            if (PLATE_BY_ID.containsKey(definition.id())) {
                LOGGER.error("Duplicate ballistic plate id {} in {}，已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            if (BuiltInRegistries.ITEM.containsKey(definition.id())) {
                LOGGER.error("插板 id {} 已经被别的物品占用了（{}），已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            BallisticPlateItem item = Registry.register(BuiltInRegistries.ITEM, definition.id(),
                    new BallisticPlateItem(new Item.Properties()
                            .stacksTo(1)
                            .rarity(definition.rarity())
                            .durability(definition.durability())
                            .setId(ResourceKey.create(Registries.ITEM, definition.id())),
                            definition.armor(), definition.toughness(), definition.level(),
                            definition.resistance(), definition.tooltipPrefix()));
            definition.setItem(item);
            PLATES.add(definition);
            PLATE_BY_ID.put(definition.id(), definition);
            PLATE_BY_ITEM.put(item, definition);
        }
        LOGGER.info("Registered {} ballistic plate(s): {}", PLATES.size(),
                PLATES.stream().map(definition -> definition.name() + "(Lv." + definition.level() + ")")
                        .toList());
    }

    private static PlateDefinition parsePlate(String name, String json) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            Identifier id = ItemDataParse.idOf(object, name);
            int level = ItemDataParse.intOf(object, "level", 1);
            if (level < 1) {
                throw new IllegalArgumentException("level 必须 >= 1");
            }
            boolean resistance = !object.has("resistance") || ItemDataParse.flagOf(object, "resistance");
            double armor = ItemDataParse.doubleOf(object, "armor", 3.0);
            double toughness = ItemDataParse.doubleOf(object, "toughness", 1.0);
            int durability = ItemDataParse.intOf(object, "durability", 300);
            if (armor < 0.0 || toughness < 0.0 || durability < 1) {
                throw new IllegalArgumentException("armor / toughness 不能为负，durability 至少为 1");
            }
            return new PlateDefinition(name, id, level, resistance, armor, toughness, durability,
                    ItemDataParse.rarityOf(object),
                    ItemDataParse.tooltipPrefixOf(object, name),
                    ItemDataParse.orderOf(object));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to parse ballistic plate data file: {}", name, e);
            return null;
        }
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        List<ChestRigDefinition> parsed = new ArrayList<>();
        for (Map.Entry<String, String> entry : ModRegistry.collectJsonFiles(DATA_PATH).entrySet()) {
            ChestRigDefinition definition = parse(entry.getKey(), entry.getValue());
            if (definition != null) {
                parsed.add(definition);
            }
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("No chest rig definitions found under " + DATA_PATH);
        }
        parsed.sort(Comparator.comparingInt(ChestRigDefinition::order)
                .thenComparing(ChestRigDefinition::name));
        for (ChestRigDefinition definition : parsed) {
            if (BY_ID.containsKey(definition.id())) {
                LOGGER.error("Duplicate chest rig id {} in {}，已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            if (BuiltInRegistries.ITEM.containsKey(definition.id())) {
                LOGGER.error("胸挂 id {} 已经被别的物品占用了（{}），已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            ChestRigItem item = Registry.register(BuiltInRegistries.ITEM, definition.id(),
                    new ChestRigItem(new Item.Properties()
                            .stacksTo(1)
                            .rarity(definition.rarity())
                            .setId(ResourceKey.create(Registries.ITEM, definition.id()))
                            .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST)
                                    .setEquipSound(SoundEvents.ARMOR_EQUIP_NETHERITE)
                                    .setSwappable(true)
                                    .setDispensable(true)
                                    .setEquipOnInteract(true)
                                    .setDamageOnHurt(false)
                                    .build()),
                            definition.tooltipPrefix(), definition.compartments()));
            definition.setItem(item);
            DEFINITIONS.add(definition);
            BY_ID.put(definition.id(), definition);
            BY_ITEM.put(item, definition);
        }
        LOGGER.info("Registered {} chest rig(s): {}", DEFINITIONS.size(),
                DEFINITIONS.stream().map(definition -> definition.name() + "(" + definition.sizeLabel()
                        + ", tier " + definition.tier() + ")").toList());
    }

    private static ChestRigDefinition parse(String name, String json) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            Identifier id = ItemDataParse.idOf(object, name);
            List<ChestRigItem.Compartment> compartments = new ArrayList<>();
            for (int[] size : ItemDataParse.compartmentsOf(object)) {
                compartments.add(new ChestRigItem.Compartment(size[0], size[1]));
            }
            return new ChestRigDefinition(name, id, compartments,
                    ItemDataParse.tooltipPrefixOf(object, name),
                    ItemDataParse.rarityOf(object),
                    ItemDataParse.tierOf(object),
                    ItemDataParse.mountOf(object, ItemMount.DEFAULT_CHEST_RIG),
                    ItemDataParse.orderOf(object));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to parse chest rig data file: {}", name, e);
            return null;
        }
    }

    /** 按创造页签顺序排好的全部胸挂定义。 */
    public static List<ChestRigDefinition> definitions() {
        return List.copyOf(DEFINITIONS);
    }

    public static ChestRigDefinition definitionOf(Item item) {
        return item == null ? null : BY_ITEM.get(item);
    }

    public static ChestRigDefinition definitionById(Identifier id) {
        return BY_ID.get(id);
    }

    /** 按创造页签顺序排好的全部防弹插板定义。 */
    public static List<PlateDefinition> plateDefinitions() {
        return List.copyOf(PLATES);
    }

    public static PlateDefinition plateDefinitionOf(Item item) {
        return item == null ? null : PLATE_BY_ITEM.get(item);
    }

    public static PlateDefinition plateDefinitionById(Identifier id) {
        return PLATE_BY_ID.get(id);
    }

    /** 插板等级；不是数据驱动的插板时返回 0。 */
    public static int plateLevelOf(ItemStack stack) {
        if (stack.getItem() instanceof BallisticPlateItem plate) {
            return plate.level();
        }
        return 0;
    }

    /** 这件胸挂的模型挂载参数；不是数据驱动的胸挂时退回缺省参数。 */
    public static ItemMount mountOf(Item item) {
        ChestRigDefinition definition = definitionOf(item);
        return definition == null ? ItemMount.DEFAULT_CHEST_RIG : definition.mount();
    }
}
