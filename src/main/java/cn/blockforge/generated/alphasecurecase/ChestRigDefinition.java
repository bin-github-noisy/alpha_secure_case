package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Rarity;

/**
 * 一种防弹胸挂的定义，数据来自 data/alpha_secure_case/chest_rig/&lt;name&gt;.json。
 * 物品 ID、储物分区、稀有度、提示文本前缀、模型挂载参数都由此决定；
 * 两个防弹插板槽是所有胸挂共用的固定结构。
 */
public final class ChestRigDefinition {
    private final String name;
    private final Identifier id;
    private final List<ChestRigItem.Compartment> compartments;
    private final String tooltipPrefix;
    private final Rarity rarity;
    private final int tier;
    private final ItemMount mount;
    private final int order;
    private ChestRigItem item;

    public ChestRigDefinition(String name, Identifier id, List<ChestRigItem.Compartment> compartments,
                              String tooltipPrefix, Rarity rarity, int tier, ItemMount mount, int order) {
        this.name = name;
        this.id = id;
        this.compartments = List.copyOf(compartments);
        this.tooltipPrefix = tooltipPrefix;
        this.rarity = rarity;
        this.tier = tier;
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

    public List<ChestRigItem.Compartment> compartments() {
        return this.compartments;
    }

    /** 提示文本前缀，对应 tooltip.alpha_secure_case.&lt;前缀&gt;_* 这些语言键。 */
    public String tooltipPrefix() {
        return this.tooltipPrefix;
    }

    public Rarity rarity() {
        return this.rarity;
    }

    /** 胸挂等级：正整数，和插板等级一起换算抗性提升与保护的档位。 */
    public int tier() {
        return this.tier;
    }

    public ItemMount mount() {
        return this.mount;
    }

    /** 创造模式页签里的排序权重，越小越靠前。 */
    public int order() {
        return this.order;
    }

    public ChestRigItem item() {
        return this.item;
    }

    void setItem(ChestRigItem item) {
        this.item = item;
    }

    /** 例如 "4×3+2×1"：各储物分区尺寸用加号连起来。 */
    public String sizeLabel() {
        StringBuilder builder = new StringBuilder();
        for (ChestRigItem.Compartment compartment : this.compartments) {
            if (builder.length() > 0) {
                builder.append('+');
            }
            builder.append(compartment.sizeLabel());
        }
        return builder.toString();
    }

    public int storageSlots() {
        int total = 0;
        for (ChestRigItem.Compartment compartment : this.compartments) {
            total += compartment.slots();
        }
        return total;
    }
}
