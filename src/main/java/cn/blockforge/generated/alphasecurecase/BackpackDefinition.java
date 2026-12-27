package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Rarity;

/**
 * 一种背包的定义，数据来自 data/alpha_secure_case/backpack/&lt;name&gt;.json。
 * 物品 ID、储物分区、稀有度、提示文本前缀、开局是否发放、是否带雷达、模型挂载参数都由此决定。
 */
public final class BackpackDefinition {
    private final String name;
    private final Identifier id;
    private final List<BackpackItem.Compartment> compartments;
    private final String tooltipPrefix;
    private final Rarity rarity;
    private final boolean grantOnFirstJoin;
    private final boolean radar;
    private final ItemMount mount;
    private final int order;
    private BackpackItem item;

    public BackpackDefinition(String name, Identifier id, List<BackpackItem.Compartment> compartments,
                              String tooltipPrefix, Rarity rarity, boolean grantOnFirstJoin,
                              boolean radar, ItemMount mount, int order) {
        this.name = name;
        this.id = id;
        this.compartments = List.copyOf(compartments);
        this.tooltipPrefix = tooltipPrefix;
        this.rarity = rarity;
        this.grantOnFirstJoin = grantOnFirstJoin;
        this.radar = radar;
        this.mount = mount;
        this.order = order;
    }

    /** 数据文件名（不含 .json）。 */
    public String name() {
        return this.name;
    }

    public Identifier id() {
        return this.id;
    }

    public List<BackpackItem.Compartment> compartments() {
        return this.compartments;
    }

    /** 提示文本前缀，对应 tooltip.alpha_secure_case.&lt;前缀&gt;_* 这些语言键。 */
    public String tooltipPrefix() {
        return this.tooltipPrefix;
    }

    public Rarity rarity() {
        return this.rarity;
    }

    /** 首次进入存档时是否自动发一只。 */
    public boolean grantOnFirstJoin() {
        return this.grantOnFirstJoin;
    }

    /** 背在身上时是否显示周围玩家与敌对生物（COMM 3 BVS 的功能）。 */
    public boolean radar() {
        return this.radar;
    }

    public ItemMount mount() {
        return this.mount;
    }

    /** 创造模式页签里的排序权重，越小越靠前。 */
    public int order() {
        return this.order;
    }

    public BackpackItem item() {
        return this.item;
    }

    void setItem(BackpackItem item) {
        this.item = item;
    }

    /** 例如 "4×3" 或 "2×7+1×4"，由物品自己按分区算。 */
    public String sizeLabel() {
        return this.item == null ? "" : this.item.sizeLabel();
    }

    public int slots() {
        return this.item == null ? 0 : this.item.slots();
    }
}
