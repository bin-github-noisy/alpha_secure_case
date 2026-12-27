package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;

/**
 * 背包类物品：参考安全箱写的普通背包，装在背包界面盾牌槽上方的背包槽位里，按 N 键打开。
 * 支持不同尺寸和多个储物分区（核战前军用小挎包 3×3、旅行包 4×3、
 * LolKek 3F Transfer 3×4 主仓 + 2 个 1×1 副袋、COMM 3 BVS 2×7 主仓 + 1×4 副仓、
 * USSOCOM SATL Bridger 两个 3×4 副仓 + 一个 6×2 主仓），分区尺寸由物品实例决定。
 * 内容保存在物品自己的 minecraft:container 组件里，取下来内容跟着走。
 * 允许背包套包（包里再放背包），从身上背的那只算起最多叠 3 层。
 * 它不是安全箱：不参与安全箱数据表，不加负重、不减速，死亡后会连同内容一起掉落。
 */
public class BackpackItem extends Item {
    public static final int SATCHEL_COLUMNS = 3;
    public static final int SATCHEL_ROWS = 3;
    public static final int TRAVEL_COLUMNS = 4;
    public static final int TRAVEL_ROWS = 3;
    /** LolKek 3F Transfer 旅行背包：3×4 主仓，外加 2 个 1×1 副袋。 */
    public static final int LOLKEK_COLUMNS = 3;
    public static final int LOLKEK_ROWS = 4;
    public static final int LOLKEK_EXTRA_SLOTS = 2;
    /** USSOCOM SATL Bridger 突击背包：两个 3×4 副仓 + 一个 6×2 主仓，共 36 格。 */
    public static final int SATL_SIDE_COLUMNS = 3;
    public static final int SATL_SIDE_ROWS = 4;
    public static final int SATL_BASE_COLUMNS = 6;
    public static final int SATL_BASE_ROWS = 2;
    /** 背包最多套 3 层：身上背的那只算第 1 层，包里的背包第 2 层，最多到第 3 层。 */
    public static final int MAX_NESTING_DEPTH = 3;

    /** 一个储物分区：columns × rows 的矩形格子块。 */
    public record Compartment(int columns, int rows) {
        public Compartment {
            columns = Math.max(1, columns);
            rows = Math.max(1, rows);
        }

        public int slots() {
            return this.columns * this.rows;
        }

        public String sizeLabel() {
            return this.columns + "×" + this.rows;
        }

        /** 1×1 副袋在界面里排成主仓右侧的一列。 */
        public boolean pouch() {
            return this.columns == 1 && this.rows == 1;
        }
    }

    private final List<Compartment> compartments;
    private final String tooltipPrefix;

    public BackpackItem(Properties properties, int columns, int rows, String tooltipPrefix) {
        this(properties, List.of(new Compartment(columns, rows)), tooltipPrefix);
    }

    public BackpackItem(Properties properties, int columns, int rows, int extraSlots, String tooltipPrefix) {
        this(properties, withPouches(columns, rows, extraSlots), tooltipPrefix);
    }

    public BackpackItem(Properties properties, List<Compartment> compartments, String tooltipPrefix) {
        super(properties);
        if (compartments.isEmpty()) {
            throw new IllegalArgumentException("背包至少需要一个储物分区");
        }
        this.compartments = List.copyOf(compartments);
        this.tooltipPrefix = tooltipPrefix;
    }

    private static List<Compartment> withPouches(int columns, int rows, int extraSlots) {
        List<Compartment> list = new ArrayList<>();
        list.add(new Compartment(columns, rows));
        for (int i = 0; i < Math.max(0, extraSlots); i++) {
            list.add(new Compartment(1, 1));
        }
        return list;
    }

    public List<Compartment> compartments() {
        return this.compartments;
    }

    /** 这只背包一共能装多少格：所有分区的格子数之和。 */
    public int slots() {
        int total = 0;
        for (Compartment compartment : this.compartments) {
            total += compartment.slots();
        }
        return total;
    }

    public String sizeLabel() {
        List<Compartment> main = new ArrayList<>();
        int pouches = 0;
        for (Compartment compartment : this.compartments) {
            if (compartment.pouch()) {
                pouches++;
            } else {
                main.add(compartment);
            }
        }
        if (main.size() == 1) {
            String label = main.get(0).sizeLabel();
            return pouches > 0 ? label + "+" + pouches : label;
        }
        StringBuilder builder = new StringBuilder();
        for (Compartment compartment : this.compartments) {
            if (builder.length() > 0) {
                builder.append('+');
            }
            builder.append(compartment.sizeLabel());
        }
        return builder.toString();
    }

    /** 这只背包自己一共套了多少层：普通物品是 0，空背包是 1，包里有背包则是 2，以此类推。 */
    public static int nestingDepth(ItemStack stack) {
        return nestingDepth(stack, 0);
    }

    private static int nestingDepth(ItemStack stack, int guard) {
        if (guard > MAX_NESTING_DEPTH || stack.isEmpty() || !(stack.getItem() instanceof BackpackItem)) {
            return 0;
        }
        int deepest = 0;
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        for (ItemStack inner : contents.nonEmptyItemCopyStream().toList()) {
            int innerDepth = nestingDepth(inner, guard + 1);
            if (innerDepth > deepest) {
                deepest = innerDepth;
            }
        }
        return 1 + deepest;
    }

    /** 按「放进身上背的最外层背包」来判断能不能放。 */
    public static boolean canStore(ItemStack stack) {
        return canStore(stack, 1);
    }

    /**
     * 背包能放的物品：普通物品都能放，安全箱和防弹胸挂永远不能塞进来；
     * 背包可以套包，但 containerLayer 这一层再加上包里已有的层数不能超过 3 层。
     * containerLayer 是当前正在编辑的背包处在第几层（身上背的是第 1 层）。
     */
    public static boolean canStore(ItemStack stack, int containerLayer) {
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        // 安全箱、防弹胸挂都不进背包：胸挂自己也能装东西，放进来就能一层层互套下去，
        // 物品 NBT 会指数级膨胀，撑爆客户端 2MB 的 NBT 接收上限直接掉线。
        if (item instanceof SecureCaseItem || item instanceof ChestRigItem) {
            return false;
        }
        if (item instanceof BackpackItem) {
            int depth = nestingDepth(stack);
            return depth > 0 && containerLayer + depth <= MAX_NESTING_DEPTH;
        }
        return item.canFitInsideContainerItems();
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_capacity")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_usage")
                .withStyle(ChatFormatting.GOLD));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_normal")
                .withStyle(ChatFormatting.YELLOW));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.backpack_nesting")
                .withStyle(ChatFormatting.AQUA));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case." + this.tooltipPrefix + "_remark2")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        ItemContainerContents contents = stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        contents.addToTooltip(context, tooltip, flag, stack);
    }
}
