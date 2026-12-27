package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

/**
 * 一种安全箱的定义。数据来自 data/alpha_secure_case/secure_case/&lt;name&gt;.json，
 * 物品注册 ID、储物格尺寸、首次进入存档是否赠送、物品备注都由此决定。
 */
public final class SecureCaseDefinition {
    private final String name;
    private final Identifier id;
    private final int width;
    private final int height;
    private final int extraWidth;
    private final int extraHeight;
    private final boolean grantOnFirstJoin;
    private final double weight;
    private final String remarkKey;
    private final List<String> remark;
    private Item item;

    public SecureCaseDefinition(String name, int width, int height, int extraWidth, int extraHeight,
                                boolean grantOnFirstJoin, double weight, String remarkKey,
                                List<String> remark) {
        this.name = name;
        this.id = ModRegistry.id(name);
        this.width = width;
        this.height = height;
        this.extraWidth = Math.max(0, extraWidth);
        this.extraHeight = this.extraWidth > 0 ? Math.min(Math.max(0, extraHeight), height) : 0;
        this.grantOnFirstJoin = grantOnFirstJoin;
        this.weight = Math.max(0.0, weight);
        this.remarkKey = remarkKey;
        this.remark = List.copyOf(remark);
    }

    public String name() {
        return this.name;
    }

    public Identifier id() {
        return this.id;
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    /** 侧袋宽度（列数），0 表示没有侧袋。 */
    public int extraWidth() {
        return this.extraWidth;
    }

    /** 侧袋高度（行数）。 */
    public int extraHeight() {
        return this.extraHeight;
    }

    public boolean hasPocket() {
        return this.extraWidth > 0 && this.extraHeight > 0;
    }

    /** 侧袋在竖直方向上相对主网格居中。 */
    public int pocketRowStart() {
        return Math.max(0, (this.height - this.extraHeight) / 2);
    }

    /** 主网格右侧紧邻侧袋，占用的总列数。 */
    public int totalColumns() {
        return this.width + this.extraWidth;
    }

    /** 存储网格 (column,row) 位置上的槽格是否属于这个安全箱（主格或侧袋）。 */
    public boolean cellActive(int column, int row) {
        if (column >= 0 && column < this.width && row >= 0 && row < this.height) {
            return true;
        }
        return this.hasPocket()
                && column >= this.width && column < this.totalColumns()
                && row >= this.pocketRowStart() && row < this.pocketRowStart() + this.extraHeight;
    }

    /** 例如 "2×4" 或 "2×4+1×2"。 */
    public String sizeLabel() {
        return this.hasPocket()
                ? this.width + "×" + this.height + "+" + this.extraWidth + "×" + this.extraHeight
                : this.width + "×" + this.height;
    }

    public int slots() {
        return this.width * this.height + this.extraWidth * this.extraHeight;
    }

    public boolean grantOnFirstJoin() {
        return this.grantOnFirstJoin;
    }

    /** 安全箱重量（千克），来自数据文件的 weight 字段，缺省按格数推算。 */
    public double weight() {
        return this.weight;
    }

    /**
     * 背着这个安全箱时的移动速度惩罚比例（0.12 表示 -12%）。
     * 按重量跟所有安全箱里最重的那只做归一化，最重的刚好 -12%，格数越多惩罚越大。
     */
    public double speedPenalty() {
        double maxWeight = ModRegistry.maxWeight();
        if (maxWeight <= 0.0 || this.weight <= 0.0) {
            return 0.0;
        }
        return Math.min(0.12, 0.12 * this.weight / maxWeight);
    }

    /** 语言键备注，非空时优先于数据文件里的直接文本。 */
    public String remarkKey() {
        return this.remarkKey;
    }

    /** 数据文件 remark 字段里写的直接文本，按行返回。 */
    public List<String> remark() {
        return this.remark;
    }

    public Item item() {
        return this.item;
    }

    void setItem(Item item) {
        this.item = item;
    }
}
