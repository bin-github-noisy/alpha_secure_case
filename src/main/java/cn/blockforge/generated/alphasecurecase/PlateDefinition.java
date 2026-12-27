package cn.blockforge.generated.alphasecurecase;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Rarity;

/**
 * 一种防弹插板的定义，数据来自 data/alpha_secure_case/plate/&lt;name&gt;.json。
 * 插板等级 level 会和胸挂的 tier 一起换算成抗性提升与保护的档位，
 * resistance 为 false 时只算保护不算抗性提升；
 * 护甲、韧性、耐久、稀有度和提示文本前缀也由数据文件决定。
 */
public final class PlateDefinition {
    private final String name;
    private final Identifier id;
    private final int level;
    private final boolean resistance;
    private final double armor;
    private final double toughness;
    private final int durability;
    private final Rarity rarity;
    private final String tooltipPrefix;
    private final int order;
    private BallisticPlateItem item;

    public PlateDefinition(String name, Identifier id, int level, boolean resistance, double armor,
                           double toughness, int durability, Rarity rarity, String tooltipPrefix,
                           int order) {
        this.name = name;
        this.id = id;
        this.level = level;
        this.resistance = resistance;
        this.armor = armor;
        this.toughness = toughness;
        this.durability = durability;
        this.rarity = rarity;
        this.tooltipPrefix = tooltipPrefix;
        this.order = order;
    }

    /** 数据文件名（不含 .json）。 */
    public String name() {
        return this.name;
    }

    public Identifier id() {
        return this.id;
    }

    /** 插板等级，正整数，默认 1。 */
    public int level() {
        return this.level;
    }

    /** 装进胸挂后是否参与抗性提升的换算，数据文件里的 resistance 字段，默认 true。 */
    public boolean resistance() {
        return this.resistance;
    }

    public double armor() {
        return this.armor;
    }

    public double toughness() {
        return this.toughness;
    }

    public int durability() {
        return this.durability;
    }

    public Rarity rarity() {
        return this.rarity;
    }

    public String tooltipPrefix() {
        return this.tooltipPrefix;
    }

    /** 创造模式页签里的排序权重，越小越靠前。 */
    public int order() {
        return this.order;
    }

    public BallisticPlateItem item() {
        return this.item;
    }

    void setItem(BallisticPlateItem item) {
        this.item = item;
    }
}
