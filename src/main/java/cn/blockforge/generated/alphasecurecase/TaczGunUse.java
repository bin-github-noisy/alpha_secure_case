package cn.blockforge.generated.alphasecurecase;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;

/**
 * 通过反射接入 TaCZ 自己的持枪与开火流程，让拾荒者用手中的枪"真开火"。
 *
 * <p>TaCZ 把整套持枪状态（{@code IGunOperator}）挂在所有 {@link LivingEntity} 上，服务端的
 * {@code shoot} 方法本来就是给网络包调用的：它自己检查弹匣与冷却、按枪械数据扣子弹、
 * 生成 TaCZ 的子弹实体（伤害、弹道、穿甲、散射、曳光弹都来自枪包里的数值），
 * 并通过 TaCZ 的音效系统向附近玩家播放枪声。这里只需反射调用它，再把结果翻译成 AI 能看懂的几种情况。</p>
 *
 * <p>TaCZ 是可选依赖（本模组不编译依赖它），所以每个类、方法都用反射查找；
 * 没装 TaCZ 或某个方法找不到时，所有方法都安全地返回失败，由调用方决定退路。</p>
 */
final class TaczGunUse {
    /** 一次开火在 TaCZ 服务端流程里的结果，只保留 AI 需要区分的几种。 */
    enum Outcome { SUCCESS, COOL_DOWN, NO_AMMO, NEED_BOLT, NOT_READY, FAILED }

    private static final Class<?> OPERATOR = find("com.tacz.guns.api.entity.IGunOperator");
    private static final Class<?> GUN_API = find("com.tacz.guns.api.item.IGun");
    private static final Class<?> TIMELESS_API = find("com.tacz.guns.api.TimelessAPI");
    private static final Class<?> SOUND_MANAGER = find("com.tacz.guns.sound.SoundManager");
    private static final Class<?> GUN_INDEX = find("com.tacz.guns.resource.index.CommonGunIndex");
    private static final Class<?> GUN_DATA = find("com.tacz.guns.resource.pojo.data.gun.GunData");
    private static final Class<?> BULLET_DATA = find("com.tacz.guns.resource.pojo.data.gun.BulletData");
    private static final Class<?> SMITH_RECIPE = find("com.tacz.guns.crafting.GunSmithTableRecipe");
    private static final Class<?> SMITH_RESULT = find("com.tacz.guns.crafting.result.GunSmithTableResult");
    private static final Class<?> SMITH_INGREDIENT = find("com.tacz.guns.crafting.GunSmithTableIngredient");
    private static final Class<?> RELOAD_DATA = find("com.tacz.guns.resource.pojo.data.gun.GunReloadData");
    private static final Class<?> RELOAD_TIME = find("com.tacz.guns.resource.pojo.data.gun.GunReloadTime");
    private static final Class<?> FIRE_MODE = find("com.tacz.guns.api.item.gun.FireMode");

    private static final Method FROM_LIVING = method(OPERATOR, "fromLivingEntity", LivingEntity.class);
    private static final Method INITIAL_DATA = method(OPERATOR, "initialData");
    private static final Method SHOOT = method(OPERATOR, "shoot", Supplier.class, Supplier.class);
    private static final Method BOLT = method(OPERATOR, "bolt");

    private static final Method GET_GUN = method(GUN_API, "getIGunOrNull", ItemStack.class);
    private static final Method GET_GUN_ID = method(GUN_API, "getGunId", ItemStack.class);
    private static final Method GET_DISPLAY_ID = method(GUN_API, "getGunDisplayId", ItemStack.class);
    private static final Method GET_AMMO = method(GUN_API, "getCurrentAmmoCount", ItemStack.class);
    private static final Method SET_AMMO = method(GUN_API, "setCurrentAmmoCount", ItemStack.class, int.class);
    private static final Method SET_BARREL = method(GUN_API, "setBulletInBarrel", ItemStack.class, boolean.class);
    private static final Method GET_FIRE_MODE = method(GUN_API, "getFireMode", ItemStack.class);
    private static final Method SET_FIRE_MODE = method(GUN_API, "setFireMode", ItemStack.class, FIRE_MODE);
    private static final Method GET_RPM = method(GUN_API, "getRPM", ItemStack.class);
    private static final Method USE_INVENTORY_AMMO = method(GUN_API, "useInventoryAmmo", ItemStack.class);

    private static final Method FIND_INDEX = method(TIMELESS_API, "getCommonGunIndex", Identifier.class);
    private static final Method GET_ALL_GUN_INDEX = method(TIMELESS_API, "getAllCommonGunIndex");
    private static final Method GET_GUN_DATA = method(GUN_INDEX, "getGunData");
    private static final Method AMMO_AMOUNT = method(GUN_DATA, "getAmmoAmount");
    private static final Method ROUNDS_PER_MINUTE = method(GUN_DATA, "getRoundsPerMinute");
    private static final Method GET_FIRE_MODE_SET = method(GUN_DATA, "getFireModeSet");
    private static final Method BOLT_ACTION_TIME = method(GUN_DATA, "getBoltActionTime");
    private static final Method RELOAD_DATA_GETTER = method(GUN_DATA, "getReloadData");
    private static final Method RELOAD_FEED = method(RELOAD_DATA, "getFeed");
    private static final Method RELOAD_COOLDOWN = method(RELOAD_DATA, "getCooldown");
    private static final Method TIME_EMPTY = method(RELOAD_TIME, "getEmptyTime");
    private static final Method SEND_SOUND = method(SOUND_MANAGER, "sendSoundToNearby",
            LivingEntity.class, int.class, Identifier.class, Identifier.class, String.class,
            float.class, float.class);

    private static final Method GET_BULLET_DATA = method(GUN_INDEX, "getBulletData");
    private static final Method GUN_DATA_BULLET_DATA = method(GUN_DATA, "getBulletData");
    private static final Method BULLET_DAMAGE = method(BULLET_DATA, "getDamageAmount");
    private static final Method SMITH_RECIPE_RESULT = methodByName(SMITH_RECIPE, "getResult");
    private static final Method SMITH_RECIPE_INPUTS =
            firstMethod(SMITH_RECIPE, "getInputs", "getMaterials");
    private static final Method SMITH_RESULT_STACK = methodByName(SMITH_RESULT, "getResult");
    private static final Method SMITH_INGREDIENT_ITEM =
            firstMethod(SMITH_INGREDIENT, "getIngredient", "getItem");
    private static final Method SMITH_INGREDIENT_COUNT = methodByName(SMITH_INGREDIENT, "getCount");

    /** 枪声与换弹声让多远内的玩家听见。 */
    private static final int SOUND_DISTANCE = 48;

    private TaczGunUse() {
    }

    private static Class<?> find(String name) {
        try {
            return Class.forName(name, false, TaczGunUse.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return null;
        }
    }

    private static Method method(Class<?> owner, String name, Class<?>... parameters) {
        if (owner == null) {
            return null;
        }
        for (Class<?> parameter : parameters) {
            if (parameter == null) {
                return null;
            }
        }
        try {
            return owner.getMethod(name, parameters);
        } catch (NoSuchMethodException | LinkageError unavailable) {
            return null;
        }
    }

    /** 按名字找一个无参 public 方法：TaCZ 不同版本的签名细节容易变，只认方法名最稳。 */
    private static Method methodByName(Class<?> owner, String name) {
        if (owner == null || name == null) {
            return null;
        }
        try {
            for (Method candidate : owner.getMethods()) {
                if (name.equals(candidate.getName()) && candidate.getParameterCount() == 0) {
                    return candidate;
                }
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
        return null;
    }

    /** 按几个备选名字里找到的第一个无参方法（枪包版本之间方法名不完全一致）。 */
    private static Method firstMethod(Class<?> owner, String... names) {
        for (String name : names) {
            Method found = methodByName(owner, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private static Object call(Method method, Object target, Object... arguments) {
        if (method == null) {
            return null;
        }
        try {
            return method.invoke(target, arguments);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return null;
        }
    }

    private static boolean invoke(Method method, Object target, Object... arguments) {
        if (method == null) {
            return false;
        }
        try {
            method.invoke(target, arguments);
            return true;
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return false;
        }
    }

    /**
     * TaCZ 当前已加载的全部枪械 ID：默认枪包和 rebel、eft 这类附加枪包都在里面，
     * 直接读它自己的枪械索引，附加包只要装上就会被列出来。
     * 没装 TaCZ、接口对不上或正好撞上数据重载时返回空表，由调用方退回默认枪表。
     */
    static List<String> loadedGunIds() {
        Object all = call(GET_ALL_GUN_INDEX, null);
        if (!(all instanceof Iterable<?> entries)) {
            return List.of();
        }
        Set<String> ids = new LinkedHashSet<>();
        try {
            for (Object element : entries) {
                if (!(element instanceof Map.Entry<?, ?> pair)) {
                    continue;
                }
                Object key = pair.getKey();
                if (key instanceof Identifier id) {
                    ids.add(id.toString());
                } else if (key != null && String.valueOf(key).indexOf(':') > 0) {
                    ids.add(String.valueOf(key));
                }
            }
        } catch (RuntimeException concurrentReload) {
            // 枪包数据正在重载，这一轮先当拿不到，下次再取。
            return List.of();
        }
        return List.copyOf(ids);
    }

    /** 枪械索引里有没有这把枪；TaCZ 没装或查不到时返回 false。 */
    static boolean hasGun(String gun) {
        if (gun == null || FIND_INDEX == null) {
            return false;
        }
        Identifier id = Identifier.tryParse(gun);
        if (id == null) {
            return false;
        }
        Object value = call(FIND_INDEX, null, id);
        return value instanceof Optional<?> found && found.isPresent();
    }

    /** 枪械索引里这把枪的条目；没装 TaCZ、查不到时返回 null。 */
    private static Object gunIndexOf(String gun) {
        if (gun == null || FIND_INDEX == null) {
            return null;
        }
        Identifier id = Identifier.tryParse(gun);
        if (id == null) {
            return null;
        }
        Object found = call(FIND_INDEX, null, id);
        return found instanceof Optional<?> optional && optional.isPresent() ? optional.get() : null;
    }

    /**
     * 这把枪打出一发的伤害（枪包里的 damage，霰弹已经按弹丸数摊在这一个数里）。
     * 读不到枪械数据（没装 TaCZ、接口对不上）时返回 0，由调用方按缺省权重处理。
     */
    static float gunDamage(String gun) {
        Object index = gunIndexOf(gun);
        if (index == null) {
            return 0.0F;
        }
        Object bullet = call(GET_BULLET_DATA, index);
        if (bullet == null) {
            bullet = call(GUN_DATA_BULLET_DATA, call(GET_GUN_DATA, index));
        }
        if (bullet == null) {
            return 0.0F;
        }
        float damage = number(call(BULLET_DAMAGE, bullet));
        return Math.max(0.0F, damage);
    }

    /** 这个配方是不是 TaCZ 的枪械工作台配方（能在工作台上造出枪的那种）。 */
    static boolean isGunTableRecipe(Object recipe) {
        return recipe != null && SMITH_RECIPE != null && SMITH_RECIPE.isInstance(recipe);
    }

    /** 枪械工作台配方造出来的枪型 ID（读结果物品 CUSTOM_DATA 里的 GunId）；读不出返回 null。 */
    static String recipeGunId(Object recipe) {
        if (!isGunTableRecipe(recipe) || SMITH_RECIPE_RESULT == null) {
            return null;
        }
        Object result = call(SMITH_RECIPE_RESULT, recipe);
        if (!(result instanceof ItemStack) && SMITH_RESULT_STACK != null) {
            Object inner = call(SMITH_RESULT_STACK, result);
            if (inner instanceof ItemStack stack) {
                result = stack;
            }
        }
        if (!(result instanceof ItemStack stack) || stack.isEmpty()) {
            return null;
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        String gun = data.copyTag().getStringOr("GunId", "");
        return gun.isEmpty() ? null : gun;
    }

    /**
     * 枪械工作台配方要的材料，每种材料要几个就出现几次（同一种材料重复 count 次）。
     * 读不出时返回空表，调用方按"成本未知"处理。
     */
    static List<Ingredient> recipeIngredients(Object recipe) {
        if (!isGunTableRecipe(recipe) || SMITH_RECIPE_INPUTS == null) {
            return List.of();
        }
        Object inputs = call(SMITH_RECIPE_INPUTS, recipe);
        if (!(inputs instanceof Iterable<?> entries)) {
            return List.of();
        }
        List<Ingredient> materials = new ArrayList<>();
        try {
            for (Object entry : entries) {
                Object ingredient = call(SMITH_INGREDIENT_ITEM, entry);
                if (!(ingredient instanceof Ingredient material)) {
                    continue;
                }
                int count = Math.max(1, Math.round(number(call(SMITH_INGREDIENT_COUNT, entry))));
                for (int index = 0; index < Math.min(count, 64); index++) {
                    materials.add(material);
                }
            }
        } catch (RuntimeException concurrentReload) {
            return List.of();
        }
        return materials;
    }

    private static float number(Object value) {
        return value instanceof Number number ? number.floatValue() : 0.0F;
    }

    /** TaCZ 的持枪与开火接口是否都可用。 */
    static boolean available() {
        return FROM_LIVING != null && INITIAL_DATA != null && SHOOT != null
                && GET_GUN != null && GET_AMMO != null;
    }

    /** 实体身上的 TaCZ 持枪状态（TaCZ 用 Mixin 给所有 LivingEntity 装上了这套接口）。 */
    private static Object operatorOf(LivingEntity shooter) {
        if (FROM_LIVING == null) {
            return null;
        }
        try {
            return FROM_LIVING.invoke(null, shooter);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return null;
        }
    }

    private static Object gunApiOf(ItemStack gun) {
        if (gun == null || gun.isEmpty()) {
            return null;
        }
        return call(GET_GUN, null, gun);
    }

    /** 让实体的持枪状态认准当前主手这把枪（TaCZ 的 shoot / bolt 都要求先初始化过）。 */
    static boolean prepare(LivingEntity shooter) {
        Object operator = operatorOf(shooter);
        return operator != null && invoke(INITIAL_DATA, operator);
    }

    /** 生成时把弹匣装满并上膛，之后打空了由 AI 换弹。 */
    static void loadGun(ItemStack gun) {
        if (!available()) {
            return;
        }
        Object api = gunApiOf(gun);
        if (api == null) {
            return;
        }
        selectFireMode(api, gun);
        invoke(SET_AMMO, api, gun, magazineSize(gun));
        invoke(SET_BARREL, api, gun, true);
    }

    /**
     * 新枪的 NBT 里没有开火模式标签时 TaCZ 会读到 UNKNOWN，
     * 这里照 TaCZ 自己造枪的方式，把枪包允许的第一个开火模式写进去。
     */
    private static void selectFireMode(Object api, ItemStack gun) {
        Object current = call(GET_FIRE_MODE, api, gun);
        if (current instanceof Enum<?> mode && !"UNKNOWN".equals(mode.name())) {
            return;
        }
        Object value = call(GET_FIRE_MODE_SET, gunData(gun));
        if (!(value instanceof List<?> modes) || modes.isEmpty()) {
            return;
        }
        invoke(SET_FIRE_MODE, api, gun, modes.get(0));
    }

    /** 换弹完成：把弹匣补满并上膛。 */
    static boolean fillMagazine(ItemStack gun) {
        return fillMagazine(gun, Math.max(1, magazineSize(gun))) > 0;
    }

    /**
     * 换弹完成：把弹匣装进 rounds 发（不超过弹匣容量）并上膛。
     *
     * @return 实际装进弹匣的发数
     */
    static int fillMagazine(ItemStack gun, int rounds) {
        if (!available() || rounds <= 0) {
            return 0;
        }
        Object api = gunApiOf(gun);
        if (api == null) {
            return 0;
        }
        int loaded = Math.min(rounds, Math.max(1, magazineSize(gun)));
        if (!invoke(SET_AMMO, api, gun, loaded)) {
            return 0;
        }
        invoke(SET_BARREL, api, gun, true);
        return loaded;
    }

    static int ammoOf(ItemStack gun) {
        Object value = call(GET_AMMO, gunApiOf(gun), gun);
        return value instanceof Integer amount ? amount : 0;
    }

    /**
     * 这把枪是不是直接从背包里读弹药（而不是弹匣）。
     * 拾荒者没有背包，这类枪走 TaCZ 流程永远报没子弹，调用方要换退路。
     */
    static boolean usesInventoryAmmo(ItemStack gun) {
        return Boolean.TRUE.equals(call(USE_INVENTORY_AMMO, gunApiOf(gun), gun));
    }

    /** 枪包里这把枪的弹匣容量；查不到时按 30 发算。 */
    static int magazineSize(ItemStack gun) {
        Object value = call(AMMO_AMOUNT, gunData(gun));
        return value instanceof Integer size && size > 0 ? size : 30;
    }

    /** 射速（发/分），含枪械与开火模式差异。 */
    static int rpm(ItemStack gun) {
        Object api = gunApiOf(gun);
        Object direct = call(GET_RPM, api, gun);
        if (direct instanceof Integer rate && rate > 0) {
            return rate;
        }
        Object fallback = call(ROUNDS_PER_MINUTE, gunData(gun));
        return fallback instanceof Integer rate && rate > 0 ? rate : 300;
    }

    /** 当前开火模式：AUTO / SEMI / BURST。 */
    static String fireMode(ItemStack gun) {
        Object mode = call(GET_FIRE_MODE, gunApiOf(gun), gun);
        return mode instanceof Enum<?> value ? value.name() : "AUTO";
    }

    /** 两发之间的间隔（刻）：半自动多给一点扳机间隔，全自动按射速走。 */
    static int shootIntervalTicks(ItemStack gun) {
        if ("SEMI".equals(fireMode(gun))) {
            return 10;
        }
        return Math.max(1, 1200 / Math.max(30, rpm(gun)));
    }

    /** 空仓换弹需要的时长（刻），取枪包里 feed / cooldown 两段里较长的一段。 */
    static int reloadTicks(ItemStack gun) {
        Object reload = call(RELOAD_DATA_GETTER, gunData(gun));
        float seconds = Math.max(
                seconds(call(TIME_EMPTY, call(RELOAD_FEED, reload))),
                seconds(call(TIME_EMPTY, call(RELOAD_COOLDOWN, reload))));
        if (seconds <= 0.0F) {
            seconds = 2.0F;
        }
        return Math.max(10, Math.min(120, Math.round(seconds * 20.0F)));
    }

    /** 拉栓（栓动枪）需要的时长（刻）。 */
    static int boltTicks(ItemStack gun) {
        float seconds = seconds(call(BOLT_ACTION_TIME, gunData(gun)));
        if (seconds <= 0.0F) {
            seconds = 1.0F;
        }
        return Math.max(4, Math.min(60, Math.round(seconds * 20.0F) + 2));
    }

    private static Object gunData(ItemStack gun) {
        Object api = gunApiOf(gun);
        if (api == null || FIND_INDEX == null) {
            return null;
        }
        Object id = call(GET_GUN_ID, api, gun);
        if (!(id instanceof Identifier gunId)) {
            return null;
        }
        Object found = call(FIND_INDEX, null, gunId);
        if (!(found instanceof Optional<?> optional) || optional.isEmpty()) {
            return null;
        }
        return call(GET_GUN_DATA, optional.get());
    }

    private static float seconds(Object value) {
        return value instanceof Number number ? number.floatValue() : 0.0F;
    }

    /**
     * 用实体手里的枪朝指定方向开一枪，走的是 TaCZ 自己的服务端开火流程。
     *
     * @return 本次开火的结果，调用方据此决定继续点射、换弹还是拉栓
     */
    static Outcome shoot(LivingEntity shooter, float pitch, float yaw) {
        Object operator = operatorOf(shooter);
        if (operator == null) {
            return Outcome.FAILED;
        }
        Object result;
        try {
            result = SHOOT.invoke(operator, (Supplier<Float>) () -> pitch, (Supplier<Float>) () -> yaw);
        } catch (ReflectiveOperationException | RuntimeException failed) {
            return Outcome.FAILED;
        }
        if (!(result instanceof Enum<?> value)) {
            return Outcome.FAILED;
        }
        return switch (value.name()) {
            case "SUCCESS" -> Outcome.SUCCESS;
            case "COOL_DOWN" -> Outcome.COOL_DOWN;
            case "NO_AMMO" -> Outcome.NO_AMMO;
            case "NEED_BOLT" -> Outcome.NEED_BOLT;
            case "NOT_DRAW", "NOT_GUN", "IS_DRAWING", "IS_RELOADING", "IS_BOLTING", "IS_SPRINTING" ->
                    Outcome.NOT_READY;
            default -> Outcome.FAILED;
        };
    }

    /** 栓动枪打空枪膛后拉栓上膛（TaCZ 自己按枪械数据算时间，tick 里自动完成）。 */
    static boolean bolt(LivingEntity shooter) {
        Object operator = operatorOf(shooter);
        return operator != null && invoke(BOLT, operator);
    }

    /** 用 TaCZ 的音效系统向附近玩家播放这把枪的音效（"reload_empty" / "bolt" / ...）。 */
    static void playSound(LivingEntity shooter, String soundName, float volume, float pitch) {
        ItemStack gun = shooter.getMainHandItem();
        Object api = gunApiOf(gun);
        Object gunId = call(GET_GUN_ID, api, gun);
        if (!(gunId instanceof Identifier id)) {
            return;
        }
        Object displayId = call(GET_DISPLAY_ID, api, gun);
        Identifier display = displayId instanceof Identifier value ? value : id;
        invoke(SEND_SOUND, null, shooter, SOUND_DISTANCE, id, display, soundName, volume, pitch);
    }
}
