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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 数据驱动的背包注册表：启动时扫描所有模组（含附加包）的
 * data/alpha_secure_case/backpack/*.json，按每个 JSON 里声明的物品 ID、储物分区、
 * 稀有度和挂载参数注册背包物品。
 * 新增背包只要加一个 JSON 数据文件，再补上物品模型、贴图、语言文件和配方。
 */
public final class BackpackRegistry {
    public static final String DATA_PATH = "data/" + GeneratedMod.MOD_ID + "/backpack";
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    private static final List<BackpackDefinition> DEFINITIONS = new ArrayList<>();
    private static final Map<Identifier, BackpackDefinition> BY_ID = new LinkedHashMap<>();
    private static final Map<Item, BackpackDefinition> BY_ITEM = new HashMap<>();
    private static BackpackDefinition starter;
    private static boolean loaded;

    private BackpackRegistry() {
    }

    /** 在 onInitialize 里调用一次：先读数据注册物品，再注册背包装备容器与界面类型。 */
    public static void init() {
        load();
        PlayerBackpackData.init();
        BackpackMenu.init();
    }

    private static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        List<BackpackDefinition> parsed = new ArrayList<>();
        for (Map.Entry<String, String> entry : ModRegistry.collectJsonFiles(DATA_PATH).entrySet()) {
            BackpackDefinition definition = parse(entry.getKey(), entry.getValue());
            if (definition != null) {
                parsed.add(definition);
            }
        }
        if (parsed.isEmpty()) {
            throw new IllegalStateException("No backpack definitions found under " + DATA_PATH);
        }
        parsed.sort(Comparator.comparingInt(BackpackDefinition::order)
                .thenComparing(BackpackDefinition::name));
        for (BackpackDefinition definition : parsed) {
            if (BY_ID.containsKey(definition.id())) {
                LOGGER.error("Duplicate backpack id {} in {}，已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            if (BuiltInRegistries.ITEM.containsKey(definition.id())) {
                LOGGER.error("背包 id {} 已经被别的物品占用了（{}），已跳过该数据文件",
                        definition.id(), definition.name());
                continue;
            }
            BackpackItem item = Registry.register(BuiltInRegistries.ITEM, definition.id(),
                    new BackpackItem(new Item.Properties()
                            .stacksTo(1)
                            .rarity(definition.rarity())
                            .setId(ResourceKey.create(Registries.ITEM, definition.id())),
                            definition.compartments(), definition.tooltipPrefix()));
            definition.setItem(item);
            DEFINITIONS.add(definition);
            BY_ID.put(definition.id(), definition);
            BY_ITEM.put(item, definition);
        }
        starter = DEFINITIONS.stream()
                .filter(BackpackDefinition::grantOnFirstJoin)
                .findFirst()
                .orElse(DEFINITIONS.get(0));
        LOGGER.info("Registered {} backpack(s): {}", DEFINITIONS.size(),
                DEFINITIONS.stream().map(definition -> definition.name() + "(" + definition.sizeLabel() + ")")
                        .toList());
    }

    private static BackpackDefinition parse(String name, String json) {
        try {
            JsonObject object = JsonParser.parseString(json).getAsJsonObject();
            Identifier id = ItemDataParse.idOf(object, name);
            List<BackpackItem.Compartment> compartments = new ArrayList<>();
            for (int[] size : ItemDataParse.compartmentsOf(object)) {
                compartments.add(new BackpackItem.Compartment(size[0], size[1]));
            }
            return new BackpackDefinition(name, id, compartments,
                    ItemDataParse.tooltipPrefixOf(object, name),
                    ItemDataParse.rarityOf(object),
                    ItemDataParse.flagOf(object, "grant_on_first_join"),
                    ItemDataParse.flagOf(object, "radar"),
                    ItemDataParse.mountOf(object, ItemMount.DEFAULT_BACKPACK),
                    ItemDataParse.orderOf(object));
        } catch (RuntimeException e) {
            LOGGER.error("Failed to parse backpack data file: {}", name, e);
            return null;
        }
    }

    /** 按创造页签顺序排好的全部背包定义。 */
    public static List<BackpackDefinition> definitions() {
        return List.copyOf(DEFINITIONS);
    }

    public static BackpackDefinition definitionOf(Item item) {
        return item == null ? null : BY_ITEM.get(item);
    }

    public static BackpackDefinition definitionById(Identifier id) {
        return BY_ID.get(id);
    }

    /** 首次进入存档时自动发放的背包（数据里 grant_on_first_join 为 true 的那只）。 */
    public static BackpackDefinition starter() {
        return starter;
    }

    /** 这只背包的模型挂载参数；不是数据驱动的背包时退回缺省参数。 */
    public static ItemMount mountOf(Item item) {
        BackpackDefinition definition = definitionOf(item);
        return definition == null ? ItemMount.DEFAULT_BACKPACK : definition.mount();
    }

    /** 背在身上时是否启用雷达（数据里 radar 为 true 的背包）。 */
    public static boolean isRadar(Item item) {
        BackpackDefinition definition = definitionOf(item);
        return definition != null && definition.radar();
    }
}
