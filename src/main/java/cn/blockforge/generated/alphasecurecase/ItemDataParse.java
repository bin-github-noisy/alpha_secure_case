package cn.blockforge.generated.alphasecurecase;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Rarity;

/**
 * 背包与防弹胸挂数据文件里公共字段的解析工具。
 * 解析失败直接抛运行时异常，由注册表捕获并记日志跳过这一个文件，不影响其它数据文件。
 */
final class ItemDataParse {
    /** 单个储物分区最多 9×9，超出的数据直接判为非法。 */
    private static final int MAX_SIDE = 9;

    private ItemDataParse() {
    }

    /** 物品 ID：id 字段可写 命名空间:路径，不写时用 alpha_secure_case:&lt;文件名&gt;。 */
    static Identifier idOf(JsonObject object, String name) {
        String raw = object.has("id") && object.get("id").isJsonPrimitive()
                ? object.get("id").getAsString().trim()
                : GeneratedMod.MOD_ID + ":" + name;
        Identifier id = Identifier.tryParse(raw);
        if (id == null) {
            throw new IllegalArgumentException("id 不合法: " + raw);
        }
        return id;
    }

    /** 提示文本前缀：不写时与文件名相同。 */
    static String tooltipPrefixOf(JsonObject object, String name) {
        if (object.has("tooltip_prefix") && object.get("tooltip_prefix").isJsonPrimitive()) {
            String prefix = object.get("tooltip_prefix").getAsString().trim();
            if (!prefix.isEmpty()) {
                return prefix;
            }
        }
        return name;
    }

    /** 稀有度：common / uncommon / rare / epic，缺省 uncommon。 */
    static Rarity rarityOf(JsonObject object) {
        if (!object.has("rarity") || !object.get("rarity").isJsonPrimitive()) {
            return Rarity.UNCOMMON;
        }
        String raw = object.get("rarity").getAsString().trim().toUpperCase(Locale.ROOT);
        for (Rarity rarity : Rarity.values()) {
            if (rarity.name().equals(raw)) {
                return rarity;
            }
        }
        throw new IllegalArgumentException("未知 rarity: " + raw);
    }

    /** 创造模式页签里的排序权重，越小越靠前，缺省 0。 */
    static int orderOf(JsonObject object) {
        return object.has("order") && object.get("order").isJsonPrimitive()
                ? object.get("order").getAsInt()
                : 0;
    }

    /** 胸挂等级：正整数，缺省 1；和插板等级一起换算抗性提升与保护的档位。 */
    static int tierOf(JsonObject object) {
        int tier = intOf(object, "tier", 1);
        if (tier < 1) {
            throw new IllegalArgumentException("tier 必须 >= 1");
        }
        return tier;
    }

    static int intOf(JsonObject object, String key, int fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsInt()
                : fallback;
    }

    static double doubleOf(JsonObject object, String key, double fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsDouble()
                : fallback;
    }

    static boolean flagOf(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonPrimitive() && object.get(key).getAsBoolean();
    }

    /**
     * 模型挂载参数 mount：
     * scale 缩放、center_x / center_y / center_z 模型中心位置（方块）、anchor_z 贴背锚点归一化偏移。
     * 写了 center_z 就直接用它定位模型中心，否则写了 anchor_z 就按贴背锚点算，都没写则自动贴背。
     */
    static ItemMount mountOf(JsonObject object, ItemMount defaults) {
        if (!object.has("mount") || !object.get("mount").isJsonObject()) {
            return defaults;
        }
        JsonObject mount = object.getAsJsonObject("mount");
        float scale = floatOf(mount, "scale", defaults.scale());
        if (scale <= 0.0F) {
            throw new IllegalArgumentException("mount.scale 必须大于 0");
        }
        float centerX = floatOf(mount, "center_x", defaults.centerX());
        float centerY = floatOf(mount, "center_y", defaults.centerY());
        boolean fixed = mount.has("center_z") && mount.get("center_z").isJsonPrimitive();
        float centerZ = fixed ? mount.get("center_z").getAsFloat() : defaults.centerZ();
        float anchorZ = mount.has("anchor_z") && mount.get("anchor_z").isJsonPrimitive()
                ? mount.get("anchor_z").getAsFloat()
                : ItemMount.AUTO_ANCHOR;
        return new ItemMount(scale, centerX, centerY, anchorZ, centerZ, fixed);
    }

    private static float floatOf(JsonObject object, String key, float fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsFloat()
                : fallback;
    }

    /**
     * 储物分区列表：优先读 compartments（每项 [列, 行] 或 {"columns":列,"rows":行}），
     * 否则用 columns / rows 加可选的 extra_pouches（额外 1×1 副袋个数）。
     * 返回值每项是 {列, 行}。
     */
    static List<int[]> compartmentsOf(JsonObject object) {
        List<int[]> result = new ArrayList<>();
        if (object.has("compartments") && object.get("compartments").isJsonArray()) {
            JsonArray array = object.getAsJsonArray("compartments");
            for (JsonElement element : array) {
                if (element.isJsonArray() && element.getAsJsonArray().size() >= 2) {
                    JsonArray pair = element.getAsJsonArray();
                    result.add(size(pair.get(0).getAsInt(), pair.get(1).getAsInt()));
                } else if (element.isJsonObject()) {
                    JsonObject entry = element.getAsJsonObject();
                    result.add(size(intOf(entry, "columns", 1), intOf(entry, "rows", 1)));
                } else {
                    throw new IllegalArgumentException("compartments 每项要写成 [列, 行] 或 {\"columns\":..,\"rows\":..}");
                }
            }
        } else if (object.has("columns") || object.has("rows")) {
            result.add(size(intOf(object, "columns", 1), intOf(object, "rows", 1)));
            int extra = Math.max(0, intOf(object, "extra_pouches", 0));
            for (int index = 0; index < extra; index++) {
                result.add(new int[] {1, 1});
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("缺少 compartments 或 columns/rows");
        }
        return result;
    }

    private static int[] size(int columns, int rows) {
        if (columns < 1 || rows < 1 || columns > MAX_SIDE || rows > MAX_SIDE) {
            throw new IllegalArgumentException("储物分区尺寸不支持: " + columns + "×" + rows
                    + "（每边 1~" + MAX_SIDE + "）");
        }
        return new int[] {columns, rows};
    }

}
