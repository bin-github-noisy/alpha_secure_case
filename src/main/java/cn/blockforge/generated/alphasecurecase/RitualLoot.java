package cn.blockforge.generated.alphasecurecase;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.util.context.ContextMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.PlacementInfo;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 仪式圈的“合成价值”与战利品池。
 *
 * <p>价值计算顺序：数据文件里的显式价值 → 物品标签价值 → 原版/模组工作台配方的合成成本 →
 * 按稀有度、耐久、堆叠数估算的保底价值。战利品池来自 data/alpha_secure_case/ritual.json，
 * 并自动收录 TaCZ（tacz）与 NTM-NEXT（hbm）里所有材料、枪械、弹药、电路等物品，
 * 未安装对应模组时这些条目会被静默跳过。</p>
 */
public final class RitualLoot {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    private static final String DATA_PATH = "data/" + GeneratedMod.MOD_ID + "/ritual.json";
    private static final int MAX_DEPTH = 6;

    /** 自动收录的 NTM 物品路径前缀（材料、电路、武器、弹药等），避免把上千个机器方块都塞进池子。 */
    private static final List<String> NTM_PREFIXES = List.of(
            "ingot_", "plate_", "dust_", "nugget_", "billet_", "circuit_", "rod_", "powder_",
            "missile_", "gun_", "ammo_", "pellet_", "shell_", "warhead_", "part_", "weapon_",
            "battery_", "cell_", "canister_", "component_", "scrap_", "crystal_", "wire_",
            "stamp_", "mold_", "upgrade_", "hazmat_");

    /** TaCZ 自带的默认枪包里几把有代表性的枪：拿不到枪械索引时拿它们兜底。 */
    private static final List<String> TACZ_GUN_IDS = List.of(
            "tacz:ak47", "tacz:m4a1", "tacz:hk416d", "tacz:glock_17", "tacz:deagle",
            "tacz:ai_awp", "tacz:m107", "tacz:m249", "tacz:hk_mp5a5", "tacz:g36k",
            "tacz:kar98", "tacz:m700", "tacz:m870", "tacz:m1911", "tacz:m16a1",
            "tacz:aa12", "tacz:aug", "tacz:fn_fal");

    /** 枪池缓存多久刷新一次：枪包索引变了（换包、/reload）之后最多这么久跟上。 */
    private static final long GUN_POOL_TTL_NANOS = 60_000_000_000L;
    /**
     * 拾荒者选枪时弱枪相对强枪的权重倍数上界：成本最低、伤害最低的枪权重 1+该值，
     * 成本最高、伤害最高的枪权重 1。让拾荒者明显偏爱便宜、火力弱的枪，又不至于完全排除强枪。
     */
    private static final int SCAVENGER_WEAK_WEIGHT_BONUS = 9;
    /** 当前可用的枪械 ID 池，见 {@link #gunPool(MinecraftServer)}。 */
    private static volatile List<String> gunPool = List.of();
    /** 拾荒者选枪用的加权枪池（一把枪按权重重复若干次），见 {@link #buildScavengerPool}。 */
    private static volatile List<String> scavengerGunPool = List.of();
    /** 加权枪池里的合成成本是从哪个服务器读的；为 null 说明还没拿到过配方成本。 */
    private static volatile MinecraftServer scavengerCostServer;
    private static volatile long gunPoolStamp;

    private record Formula(List<Ingredient> ingredients, int outputCount) {
    }

    private record RawLoot(Identifier item, int count, int value, int weight) {
    }

    private record LootEntry(Identifier id, ItemStack stack, int value, int weight) {
    }

    private static final Map<Identifier, Integer> ITEM_VALUES = new LinkedHashMap<>();
    private static final Map<TagKey<Item>, Integer> TAG_VALUES = new LinkedHashMap<>();
    private static final List<RawLoot> RAW_LOOT = new ArrayList<>();

    private static Map<Identifier, List<Formula>> formulas = new HashMap<>();
    private static final Map<Identifier, Integer> RECIPE_VALUES = new HashMap<>();
    private static List<LootEntry> pool = List.of();
    private static MinecraftServer runtimeServer;
    private static boolean runtimeReady;

    private RitualLoot() {
    }

    /** 在 onInitialize 里调用一次，读取数据文件里的价值表与战利品条目。 */
    public static void init() {
        if (!ITEM_VALUES.isEmpty() || !RAW_LOOT.isEmpty()) {
            return;
        }
        String json = readResource(DATA_PATH);
        if (json == null) {
            LOGGER.error("Ritual data file is missing or unreadable: {}", DATA_PATH);
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            if (root.has("values") && root.get("values").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : root.getAsJsonObject("values").entrySet()) {
                    String key = entry.getKey().trim();
                    if (!entry.getValue().isJsonPrimitive()) {
                        continue;
                    }
                    int value = Math.max(1, entry.getValue().getAsInt());
                    if (key.startsWith("#")) {
                        Identifier tagId = Identifier.tryParse(key.substring(1));
                        if (tagId != null) {
                            TAG_VALUES.put(TagKey.create(Registries.ITEM, tagId), value);
                        }
                    } else {
                        Identifier itemId = Identifier.tryParse(key);
                        if (itemId != null) {
                            ITEM_VALUES.put(itemId, value);
                        }
                    }
                }
            }
            if (root.has("loot") && root.get("loot").isJsonArray()) {
                for (JsonElement element : root.getAsJsonArray("loot")) {
                    if (!element.isJsonObject()) {
                        continue;
                    }
                    JsonObject object = element.getAsJsonObject();
                    if (!object.has("item") || !object.get("item").isJsonPrimitive()) {
                        continue;
                    }
                    Identifier itemId = Identifier.tryParse(object.get("item").getAsString().trim());
                    if (itemId == null) {
                        continue;
                    }
                    int count = object.has("count") ? Math.max(1, object.get("count").getAsInt()) : 1;
                    int value = object.has("value") ? Math.max(0, object.get("value").getAsInt()) : 0;
                    int weight = object.has("weight") ? Math.max(1, object.get("weight").getAsInt()) : 1;
                    RAW_LOOT.add(new RawLoot(itemId, count, value, weight));
                }
            }
            LOGGER.info("Loaded ritual data: {} item value(s), {} tag value(s), {} loot entr(ies)",
                    ITEM_VALUES.size(), TAG_VALUES.size(), RAW_LOOT.size());
        } catch (RuntimeException e) {
            LOGGER.error("Failed to parse ritual data file", e);
        }
    }

    /** 服务器第一次用到仪式圈时构建配方成本与战利品池（此时所有模组物品和标签都已加载）。 */
    public static void prepare(MinecraftServer server) {
        if (server == null) {
            return;
        }
        if (runtimeReady && runtimeServer == server) {
            return;
        }
        runtimeServer = server;
        buildFormulas(server);
        buildPool();
        runtimeReady = true;
    }

    /** 一件物品（按堆叠数量）的合成价值。 */
    public static int stackValue(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        return unitValue(stack.getItem()) * Math.max(1, stack.getCount());
    }

    /** 单件物品的合成价值。 */
    public static int unitValue(Item item) {
        if (item == null) {
            return 0;
        }
        return unitValueInternal(item, MAX_DEPTH, new HashSet<>());
    }

    private static int unitValueInternal(Item item, int depth, Set<Identifier> visiting) {
        Identifier id = idOf(item);
        if (id != null) {
            Integer explicit = ITEM_VALUES.get(id);
            if (explicit != null) {
                return Math.max(1, explicit);
            }
        }
        Integer tag = tagValue(item);
        if (tag != null) {
            return tag;
        }
        if (depth > 0 && !formulas.isEmpty()) {
            Integer recipe = recipeValue(id, depth, visiting);
            if (recipe != null) {
                return recipe;
            }
        }
        return heuristic(item, id);
    }

    private static Integer tagValue(Item item) {
        if (TAG_VALUES.isEmpty()) {
            return null;
        }
        Holder.Reference<Item> holder = item.builtInRegistryHolder();
        for (Map.Entry<TagKey<Item>, Integer> entry : TAG_VALUES.entrySet()) {
            try {
                if (holder.is(entry.getKey())) {
                    return Math.max(1, entry.getValue());
                }
            } catch (RuntimeException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Integer recipeValue(Identifier id, int depth, Set<Identifier> visiting) {
        if (id == null) {
            return null;
        }
        Integer cached = RECIPE_VALUES.get(id);
        if (cached != null) {
            return cached > 0 ? cached : null;
        }
        List<Formula> candidates = formulas.get(id);
        if (candidates == null || candidates.isEmpty() || depth <= 0 || !visiting.add(id)) {
            return null;
        }
        int best = Integer.MAX_VALUE;
        for (Formula formula : candidates) {
            int total = 0;
            boolean possible = true;
            for (Ingredient ingredient : formula.ingredients()) {
                int min = Integer.MAX_VALUE;
                Iterator<Holder<Item>> iterator = ingredient.items().iterator();
                while (iterator.hasNext()) {
                    Item ingredientItem = iterator.next().value();
                    int value = unitValueInternal(ingredientItem, depth - 1, visiting);
                    if (value > 0) {
                        min = Math.min(min, value);
                    }
                }
                if (min == Integer.MAX_VALUE) {
                    possible = false;
                    break;
                }
                total += min;
            }
            if (possible) {
                int perItem = Math.max(1, total / Math.max(1, formula.outputCount()));
                best = Math.min(best, perItem);
            }
        }
        visiting.remove(id);
        RECIPE_VALUES.put(id, best == Integer.MAX_VALUE ? -1 : best);
        return best == Integer.MAX_VALUE ? null : best;
    }

    /** 没有显式价值和配方时的估算：稀有度、堆叠上限以及 NTM 的装备类别。 */
    private static int heuristic(Item item, Identifier id) {
        int maxStack = item.getDefaultMaxStackSize();
        int base;
        if (maxStack <= 1) {
            base = 8;
        } else if (maxStack <= 16) {
            base = 4;
        } else {
            base = 1;
        }
        int rarityMultiplier = 1 << Math.max(0, item.getDefaultInstance().getRarity().ordinal());
        int value = Math.max(1, base * rarityMultiplier);
        if (id != null && "hbm".equals(id.getNamespace())) {
            String path = id.getPath();
            if (path.startsWith("gun_")) {
                value = Math.max(value, 32);
            } else if (path.startsWith("missile_") || path.startsWith("warhead_")) {
                value = Math.max(value, 20);
            } else if (path.startsWith("circuit_")) {
                value = Math.max(value, 6);
            } else if (path.startsWith("ingot_") || path.startsWith("plate_")) {
                value = Math.max(value, 4);
            }
        }
        return value;
    }

    private static void buildFormulas(MinecraftServer server) {
        formulas = new HashMap<>();
        RECIPE_VALUES.clear();
        RecipeManager manager = server.getRecipeManager();
        if (manager == null) {
            return;
        }
        Collection<RecipeHolder<?>> recipes = manager.getRecipes();
        for (RecipeHolder<?> holder : recipes) {
            try {
                Recipe<?> recipe = holder.value();
                if (recipe.isSpecial()) {
                    continue;
                }
                PlacementInfo info = recipe.placementInfo();
                if (info == null || info.isImpossibleToPlace()) {
                    continue;
                }
                List<Ingredient> ingredients = info.ingredients();
                if (ingredients == null || ingredients.isEmpty()) {
                    continue;
                }
                List<RecipeDisplay> displays = recipe.display();
                if (displays == null || displays.isEmpty()) {
                    continue;
                }
                for (RecipeDisplay display : displays) {
                    ItemStack result = display.result().resolveForFirstStack(ContextMap.EMPTY);
                    if (result.isEmpty()) {
                        continue;
                    }
                    Identifier resultId = idOf(result.getItem());
                    if (resultId == null) {
                        continue;
                    }
                    formulas.computeIfAbsent(resultId, key -> new ArrayList<>())
                            .add(new Formula(List.copyOf(ingredients), Math.max(1, result.getCount())));
                }
            } catch (RuntimeException ignored) {
                // 某些模组的配方在空上下文下无法解析结果，跳过即可。
            }
        }
    }

    private static void buildPool() {
        List<LootEntry> built = new ArrayList<>();
        Set<Identifier> seen = new HashSet<>();
        for (RawLoot raw : RAW_LOOT) {
            if (seen.contains(raw.item())) {
                continue;
            }
            Item item = findItem(raw.item());
            if (item == null) {
                continue;
            }
            ItemStack stack = createStack(item, raw.count(), raw.item());
            if (stack.isEmpty()) {
                continue;
            }
            int value = raw.value() > 0 ? raw.value() : stackValue(stack);
            built.add(new LootEntry(raw.item(), stack, Math.max(1, value), Math.max(1, raw.weight())));
            seen.add(raw.item());
        }
        for (Object element : BuiltInRegistries.ITEM.entrySet()) {
            if (!(element instanceof Map.Entry<?, ?> entry)) {
                continue;
            }
            if (!(entry.getKey() instanceof ResourceKey<?> key) || !(entry.getValue() instanceof Item item)) {
                continue;
            }
            Identifier id = key.identifier();
            if (seen.contains(id) || !autoInclude(id)) {
                continue;
            }
            ItemStack stack = createStack(item, 1, id);
            if (stack.isEmpty()) {
                continue;
            }
            built.add(new LootEntry(id, stack, Math.max(1, unitValue(item)), 1));
            seen.add(id);
        }
        pool = built;
        LOGGER.info("Ritual loot pool ready with {} entr(ies)", pool.size());
    }

    private static boolean autoInclude(Identifier id) {
        String namespace = id.getNamespace();
        if ("tacz".equals(namespace)) {
            return true;
        }
        if (!"hbm".equals(namespace) && !"ntm".equals(namespace)) {
            return false;
        }
        String path = id.getPath();
        for (String prefix : NTM_PREFIXES) {
            if (path.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static ItemStack createStack(Item item, int count, Identifier id) {
        ItemStack stack = new ItemStack(item, Math.max(1, count));
        if (id == null || !"tacz".equals(id.getNamespace())) {
            return stack;
        }
        String path = id.getPath();
        if ("modern_kinetic_gun".equals(path)) {
            List<String> guns = gunPool();
            String gun = guns.isEmpty() ? TACZ_GUN_IDS.get(0) : guns.get(0);
            return gunStack(item, Math.max(1, count), gun);
        }
        CompoundTag tag = new CompoundTag();
        if ("ammo".equals(path) || "ammo_box".equals(path)) {
            tag.putString("AmmoId", "tacz:762x39");
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        } else if ("attachment".equals(path)) {
            tag.putString("AttachmentId", "tacz:sight_sro_dot");
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        } else if ("workbench_a".equals(path)) {
            tag.putString("BlockId", "tacz:ammo_workbench");
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        } else if ("workbench_b".equals(path)) {
            tag.putString("BlockId", "tacz:gun_workbench");
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        } else if ("workbench_c".equals(path)) {
            tag.putString("BlockId", "tacz:attachment_workbench");
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        } else if ("statue".equals(path) || "target".equals(path)) {
            tag.putString("BlockId", "tacz:" + path);
            CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        }
        return stack;
    }

    /**
     * 现在能用的枪械 ID 池：首选 TaCZ 自己的枪械索引，默认枪包和 rebel、eft 这类附加枪包
     * 都会被列进来；抓不到索引（没装 TaCZ、接口对不上）时退回内置的默认枪表，
     * 并剔掉枪包里查不到的枪，免得发出打不响的空壳。结果缓存一段时间，
     * 生成拾荒者时不用每次都去遍历索引。
     */
    private static List<String> gunPool() {
        return gunPool(runtimeServer);
    }

    private static List<String> gunPool(MinecraftServer server) {
        long now = System.nanoTime();
        List<String> cached = gunPool;
        // 缓存里没有配方成本、而这次带了服务器过来时，立刻重算一次把成本补上。
        if (!cached.isEmpty() && now - gunPoolStamp < GUN_POOL_TTL_NANOS
                && (server == null || scavengerCostServer == server)) {
            return cached;
        }
        List<String> discovered = TaczGunUse.loadedGunIds();
        List<String> resolved;
        if (!discovered.isEmpty()) {
            resolved = discovered;
        } else {
            List<String> fallback = new ArrayList<>();
            for (String gun : TACZ_GUN_IDS) {
                if (TaczGunUse.hasGun(gun)) {
                    fallback.add(gun);
                }
            }
            resolved = fallback.isEmpty() ? TACZ_GUN_IDS : List.copyOf(fallback);
        }
        MinecraftServer costsFrom = server != null ? server : runtimeServer;
        gunPool = resolved;
        scavengerGunPool = buildScavengerPool(resolved, costsFrom);
        scavengerCostServer = costsFrom;
        gunPoolStamp = now;
        return resolved;
    }

    /**
     * 拾荒者的选枪池：按"成本 + 伤害"给每把枪算一个 0~1 的强度分，越弱越便宜权重越高，
     * 把枪按权重重复若干次展开成普通列表，抽签时直接均匀取下标即可。
     *
     * <p>成本取枪包里这把枪的枪械工作台配方材料总价值（同一把枪有多个配方取最便宜的），
     * 伤害取枪械数据里的单发伤害（霰弹按弹丸数乘满）。哪一项读不到就拿中性分 0.5，
     * 两项都读不到时所有枪权重相同，退化成均匀抽取。</p>
     */
    private static List<String> buildScavengerPool(List<String> guns, MinecraftServer server) {
        if (guns.size() <= 1) {
            return guns;
        }
        Map<String, Integer> costs = server == null ? Map.of() : gunCosts(server);
        Map<String, Float> damages = new HashMap<>();
        float maxDamage = 0.0F;
        int maxCost = 0;
        for (String gun : guns) {
            float damage = TaczGunUse.gunDamage(gun);
            damages.put(gun, damage);
            maxDamage = Math.max(maxDamage, damage);
            maxCost = Math.max(maxCost, costs.getOrDefault(gun, 0));
        }
        List<String> weighted = new ArrayList<>();
        // 只拿得到一项数据时把全部权重压在这一项上，倾斜幅度不缩水；两项都拿不到就均匀抽。
        float damageWeight = maxDamage > 0.0F ? (maxCost > 0 ? 0.65F : 1.0F) : 0.0F;
        float costWeight = maxCost > 0 ? (maxDamage > 0.0F ? 0.35F : 1.0F) : 0.0F;
        float weightSum = damageWeight + costWeight;
        for (String gun : guns) {
            float damage = damages.getOrDefault(gun, 0.0F);
            int cost = costs.getOrDefault(gun, 0);
            float damageScore = maxDamage > 0.0F && damage > 0.0F
                    ? (float) (Math.log1p(damage) / Math.log1p(maxDamage))
                    : 0.5F;
            float costScore = maxCost > 0 && cost > 0
                    ? (float) (Math.log1p(cost) / Math.log1p(maxCost))
                    : 0.5F;
            // 火力是玩家挨打时最主要的手感，占大头；成本决定捡到这把枪划不划算。
            float score = weightSum > 0.0F
                    ? (damageWeight * damageScore + costWeight * costScore) / weightSum
                    : 0.5F;
            float weakness = 1.0F - Math.max(0.0F, Math.min(1.0F, score));
            int weight = 1 + Math.round(SCAVENGER_WEAK_WEIGHT_BONUS * weakness * weakness);
            for (int index = 0; index < weight; index++) {
                weighted.add(gun);
            }
        }
        return List.copyOf(weighted);
    }

    /**
     * TaCZ 各把枪的合成成本：遍历服务器配方，挑出枪械工作台配方，把材料按本模组的
     * 物品价值（显式价值 → 标签价值 → 配方成本 → 估算，见 {@link #unitValue}）累加，
     * 同一把枪有多个配方时取最便宜的那个。没装 TaCZ 或配方读不出时返回空表。
     */
    private static Map<String, Integer> gunCosts(MinecraftServer server) {
        RecipeManager manager = server.getRecipeManager();
        if (manager == null) {
            return Map.of();
        }
        if (formulas.isEmpty()) {
            // 拾荒者生成可能早于第一次仪式圈，先把配方价值表建起来，材料才算得出价。
            buildFormulas(server);
        }
        Map<String, Integer> costs = new HashMap<>();
        Collection<RecipeHolder<?>> recipes = manager.getRecipes();
        for (RecipeHolder<?> holder : recipes) {
            try {
                Recipe<?> recipe = holder.value();
                if (!TaczGunUse.isGunTableRecipe(recipe)) {
                    continue;
                }
                String gun = TaczGunUse.recipeGunId(recipe);
                if (gun == null) {
                    continue;
                }
                int total = 0;
                for (Ingredient ingredient : TaczGunUse.recipeIngredients(recipe)) {
                    total += cheapestValue(ingredient);
                }
                if (total > 0) {
                    costs.merge(gun, total, Math::min);
                }
            } catch (RuntimeException ignored) {
                // 某个模组的配方解析不了就跳过，别影响其它枪的成本。
            }
        }
        return costs;
    }

    /** 一种材料里价值最低的那个物品的价值（配方允许多个候选物品时取最省的）。 */
    private static int cheapestValue(Ingredient ingredient) {
        int min = Integer.MAX_VALUE;
        try {
            Iterator<Holder<Item>> iterator = ingredient.items().iterator();
            while (iterator.hasNext()) {
                int value = unitValue(iterator.next().value());
                if (value > 0) {
                    min = Math.min(min, value);
                }
            }
        } catch (RuntimeException ignored) {
            return 0;
        }
        return min == Integer.MAX_VALUE ? 0 : min;
    }

    /** 造一把指定枪型的枪：所有 TaCZ 枪（含附加枪包）共用 tacz:modern_kinetic_gun 物品，枪型写在 GunId 里。 */
    private static ItemStack gunStack(Item gunItem, int count, String gun) {
        ItemStack stack = new ItemStack(gunItem, Math.max(1, count));
        CompoundTag tag = new CompoundTag();
        tag.putString("GunId", gun);
        tag.putString("GunDisplayId", gun);
        CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
        return stack;
    }

    /**
     * 随机造一把 TaCZ 枪：物品共用 tacz:modern_kinetic_gun，具体枪型写在 CUSTOM_DATA 的
     * GunId / GunDisplayId 里，枪池覆盖默认枪包与 rebel、eft 等附加枪包。
     * 没装 TaCZ（或该物品不存在）时返回空物品栈，调用方自行决定退路。
     */
    public static ItemStack randomTaczGun(RandomSource random) {
        return randomTaczGun(runtimeServer, random);
    }

    /**
     * 拾荒者用的随机造枪：从加权枪池里抽，成本和伤害都低的枪出现得更多（见
     * {@link #buildScavengerPool}）。传入服务器才能读各枪的合成成本，传 null 时只按伤害加权。
     */
    public static ItemStack randomTaczGun(MinecraftServer server, RandomSource random) {
        Identifier gunItemId = Identifier.fromNamespaceAndPath("tacz", "modern_kinetic_gun");
        if (!BuiltInRegistries.ITEM.containsKey(gunItemId)) {
            return ItemStack.EMPTY;
        }
        Object value = BuiltInRegistries.ITEM.getValue(gunItemId);
        if (!(value instanceof Item gunItem)) {
            return ItemStack.EMPTY;
        }
        List<String> guns = gunPool(server);
        if (guns.isEmpty()) {
            return ItemStack.EMPTY;
        }
        List<String> weighted = scavengerGunPool;
        List<String> picks = weighted.isEmpty() ? guns : weighted;
        return gunStack(gunItem, 1, picks.get(random.nextInt(picks.size())));
    }

    /**
     * 按供品的总合成价值结算 1~5 件战利品：每件战利品从价值不超过剩余预算的条目里加权抽取，
     * 优先挑接近当前目标档位的条目，让战利品总价值贴近供品价值。
     */
    public static List<ItemStack> roll(MinecraftServer server, List<ItemStack> offerings, RandomSource random) {
        prepare(server);
        if (pool.isEmpty()) {
            return List.of();
        }
        int budget = 0;
        for (ItemStack stack : offerings) {
            budget += stackValue(stack);
        }
        budget = Math.max(1, budget);
        final int minBudget = budget;
        int count = random.nextIntBetweenInclusive(1, 5);
        List<ItemStack> loot = new ArrayList<>(count);
        int remaining = budget;
        for (int slot = 0; slot < count; slot++) {
            int slotsLeft = count - slot;
            int target = Math.max(1, remaining / slotsLeft);
            LootEntry pick = pickEntry(random, remaining, target);
            if (pick == null) {
                break;
            }
            loot.add(materialize(pick, random));
            remaining -= pick.value();
        }
        if (loot.isEmpty()) {
            LootEntry fallback = pool.stream()
                    .filter(entry -> entry.value() <= minBudget)
                    .min(Comparator.comparingInt(LootEntry::value))
                    .orElse(pool.get(0));
            loot.add(materialize(fallback, random));
        }
        return loot;
    }

    private static LootEntry pickEntry(RandomSource random, int remaining, int target) {
        List<LootEntry> eligible = new ArrayList<>();
        int bestDistance = Integer.MAX_VALUE;
        for (LootEntry entry : pool) {
            if (entry.value() > remaining) {
                continue;
            }
            eligible.add(entry);
            bestDistance = Math.min(bestDistance, valueDistance(entry.value(), target));
        }
        if (eligible.isEmpty()) {
            return null;
        }
        // 只保留价值最接近目标档位（±目标 20% 的容差）的条目，再按配置权重随机。
        int band = bestDistance + Math.max(1, target / 5);
        List<LootEntry> candidates = new ArrayList<>();
        long totalWeight = 0;
        for (LootEntry entry : eligible) {
            if (valueDistance(entry.value(), target) <= band) {
                candidates.add(entry);
                totalWeight += entry.weight();
            }
        }
        if (candidates.isEmpty()) {
            return eligible.get(0);
        }
        double roll = random.nextDouble() * totalWeight;
        for (LootEntry candidate : candidates) {
            roll -= candidate.weight();
            if (roll < 0.0) {
                return candidate;
            }
        }
        return candidates.get(candidates.size() - 1);
    }

    /** 低于目标档位的条目按差值计距，高于目标档位的条目按双倍差值计距，尽量避免超发。 */
    private static int valueDistance(int value, int target) {
        return value <= target ? target - value : (value - target) * 2;
    }

    /** 复制战利品条目；TaCZ 的枪械每次从当前枪池（含附加枪包）里随机抽一把。 */
    private static ItemStack materialize(LootEntry entry, RandomSource random) {
        ItemStack stack = entry.stack().copy();
        if ("tacz".equals(entry.id().getNamespace())
                && "modern_kinetic_gun".equals(entry.id().getPath())) {
            List<String> guns = gunPool();
            if (!guns.isEmpty()) {
                String gun = guns.get(random.nextInt(guns.size()));
                CompoundTag tag = new CompoundTag();
                tag.putString("GunId", gun);
                tag.putString("GunDisplayId", gun);
                CustomData.set(DataComponents.CUSTOM_DATA, stack, tag);
            }
        }
        return stack;
    }

    private static Identifier idOf(Item item) {
        if (item == null) {
            return null;
        }
        Object key = BuiltInRegistries.ITEM.getKey(item);
        return key instanceof Identifier identifier ? identifier : null;
    }

    private static Item findItem(Identifier id) {
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            return null;
        }
        Object value = BuiltInRegistries.ITEM.getValue(id);
        return value instanceof Item item ? item : null;
    }

    private static String readResource(String path) {
        ClassLoader loader = RitualLoot.class.getClassLoader();
        try (InputStream stream = loader.getResourceAsStream(path)) {
            if (stream == null) {
                return null;
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            LOGGER.error("Failed to read resource {}", path, e);
            return null;
        }
    }

    /** 池子里是否已经收录了某个物品（供调试/测试用）。 */
    public static boolean poolContains(Identifier id) {
        for (LootEntry entry : pool) {
            if (entry.id().equals(id)) {
                return true;
            }
        }
        return false;
    }

    public static int poolSize() {
        return pool.size();
    }

    public static List<Identifier> poolIds() {
        return pool.stream().map(LootEntry::id).toList();
    }

    public static Optional<Integer> explicitValue(Identifier id) {
        return Optional.ofNullable(ITEM_VALUES.get(id));
    }
}
