package cn.blockforge.generated.alphasecurecase;

import com.mojang.serialization.Codec;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;

/**
 * 物品栈 NBT 体积上限保护。
 *
 * <p>客户端接收 NBT 时只允许单个标签最大 2MB（NbtAccounter 的默认上限）。容器类物品
 * （安全箱、背包、防弹胸挂、针剂包）把内容存进 minecraft:container 组件，一层套一层时
 * NBT 会指数级膨胀，一旦超过 2MB，客户端会在收包时直接断开连接并抛出
 * NbtAccounterException（界面上的表现就是「连接已丢失」）。这里统一给单个物品栈设一个
 * 远低于 2MB 的体积上限：放进容器前先试算，超了就不让放；已经超标的旧物品在进入世界时
 * 清理回安全大小。</p>
 *
 * <p>注意：所有方法都必须只做有界的工作量，不能把整棵套娃树拿去真编码 NBT，也不能无限
 * 递归。旧存档里可能有几层套娃、上万件物品，清理过程一旦耗时或抛错，就会把世界加载或
 * 玩家进入卡死。所以这里改成按结构估算体积，并给遍历加节点预算和深度上限；万一估算时出
 * 现意外异常，一律按「不动它」处理，绝不把异常抛给加载流程。</p>
 */
public final class ItemNbtGuard {
    /** 单个物品栈的 NBT 上限，离客户端 2MB 硬上限留出充足余量。 */
    public static final int MAX_ITEM_NBT_BYTES = 256 * 1024;
    /** 容器树里最多允许嵌套这么多件物品。 */
    public static final int MAX_NESTED_STACKS = 512;
    /** 容器嵌套的最大层数，超过按超限处理。 */
    private static final int MAX_DEPTH = 8;

    /**
     * 单个物品栈的基础体积估算（物品 id、数量、组件外框等），故意估得偏大。
     * 注意：一个物品栈的 NBT 体积跟堆叠数量几乎没有关系（64 个一组也就多写一个数字），
     * 所以这里不能乘 stack.getCount()——否则一只装着 6 组 64 个普通物品的小背包
     * 就会被误判成几十 KB 的超限物品，格子被清空、东西也放不进去。
     */
    private static final int BASE_STACK_BYTES = 128;
    /** 单次估算允许访问的节点上限，超过就按超限处理，避免大套娃树拖慢加载。 */
    private static final int MEASURE_BUDGET = 4096;
    /** 单次清理允许处理的节点上限，超过就直接丢掉当前容器的内容。 */
    private static final int SANITIZE_BUDGET = 8192;

    private ItemNbtGuard() {
    }

    /**
     * 给持久化用的物品编码器：从存档里读出来的那一份先过一遍体积清理，再交给游戏。
     * 这样服务端一进世界发给客户端的就已经是安全体积，不用指望「玩家加入」事件和
     * 数据同步谁先跑（同步先跑的话客户端会先收到超标物品，直接 2MB 掉线）。
     */
    public static Codec<ItemStack> sanitizeOnDecode(Codec<ItemStack> codec) {
        return codec.xmap(ItemNbtGuard::sanitize, stack -> stack);
    }

    /** 一次估算过程中的可变预算。 */
    private static final class Budget {
        int remaining = MEASURE_BUDGET;
        boolean exceeded;
    }

    /**
     * 估算一个物品栈的 NBT 体积（字节）。只按容器组件递归估算，不触碰整栈编码；
     * 超过上限或预算时返回一个比上限大的值。
     */
    private static long estimateBytes(ItemStack stack, int depth, Budget budget) {
        if (stack == null || stack.isEmpty()) {
            return 0L;
        }
        if (budget.remaining-- <= 0) {
            budget.exceeded = true;
            return (long) MAX_ITEM_NBT_BYTES + 1L;
        }
        // 每个物品栈只按一份基础体积计；堆叠数量不再放大估算
        long bytes = BASE_STACK_BYTES;
        bytes += customDataBytes(stack, DataComponents.CUSTOM_DATA);
        bytes += customDataBytes(stack, DataComponents.BUCKET_ENTITY_DATA);
        if (bytes > MAX_ITEM_NBT_BYTES) {
            return bytes;
        }
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null || contents.equals(ItemContainerContents.EMPTY)) {
            return bytes;
        }
        if (depth >= MAX_DEPTH) {
            budget.exceeded = true;
            return (long) MAX_ITEM_NBT_BYTES + 1L;
        }
        for (ItemStack inner : contents.nonEmptyItemCopyStream().toList()) {
            bytes += estimateBytes(inner, depth + 1, budget);
            if (budget.exceeded || bytes > MAX_ITEM_NBT_BYTES) {
                return bytes;
            }
        }
        return bytes;
    }

    private static long customDataBytes(ItemStack stack,
                                        net.minecraft.core.component.DataComponentType<CustomData> type) {
        CustomData data = stack.get(type);
        if (data == null || data.isEmpty()) {
            return 0L;
        }
        try {
            return data.copyTag().sizeInBytes();
        } catch (Throwable ignored) {
            return BASE_STACK_BYTES;
        }
    }

    /** 这个物品栈是否已经大到会让客户端收包失败。异常时按「没有超限」处理，避免误删玩家物品。 */
    public static boolean tooBig(ItemStack stack) {
        try {
            if (stack == null || stack.isEmpty()) {
                return false;
            }
            Budget budget = new Budget();
            long bytes = estimateBytes(stack, 0, budget);
            return budget.exceeded || bytes > MAX_ITEM_NBT_BYTES;
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 把格子列表写回物品的 container 组件；全空时移除组件。 */
    public static void writeSlots(ItemStack stack, NonNullList<ItemStack> slots) {
        ItemContainerContents contents = ItemContainerContents.fromItems(slots);
        if (contents.equals(ItemContainerContents.EMPTY)) {
            stack.remove(DataComponents.CONTAINER);
        } else {
            stack.set(DataComponents.CONTAINER, contents);
        }
    }

    /**
     * 试算把 candidate 放进 containerStack 第 slot 格之后是否仍在上限内。
     * 放不下返回 false，容器的 canPlaceItem 据此挡下这次放置。
     */
    public static boolean fits(ItemStack containerStack, NonNullList<ItemStack> currentSlots,
                               int slot, ItemStack candidate) {
        try {
            if (containerStack == null || containerStack.isEmpty()
                    || currentSlots == null || slot < 0 || slot >= currentSlots.size()) {
                return false;
            }
            if (candidate == null || candidate.isEmpty()) {
                return true;
            }
            if (tooBig(candidate)) {
                return false;
            }
            NonNullList<ItemStack> provisional = NonNullList.withSize(currentSlots.size(), ItemStack.EMPTY);
            for (int index = 0; index < currentSlots.size(); index++) {
                provisional.set(index, index == slot ? candidate : currentSlots.get(index));
            }
            ItemStack provisionalStack = containerStack.copy();
            writeSlots(provisionalStack, provisional);
            return !tooBig(provisionalStack);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** 兜底：去掉内容与自定义数据，只留物品本体，保证这个栈一定很小。 */
    private static ItemStack stripToPlain(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack plain = new ItemStack(stack.getItem(), Math.max(1, stack.getCount()));
        return plain;
    }

    /**
     * 把已经超限的物品压回安全范围：先清理里面每个容器，还大就从最后一格开始清空，
     * 直到落回上限内。整个清理过程共享一个节点预算，旧存档里再大的套娃树也能在
     * 有限步数内结束；预算用尽时直接把当前容器的内容丢掉。
     */
    public static ItemStack sanitize(ItemStack stack) {
        try {
            return sanitize(stack, 0, new int[] {SANITIZE_BUDGET});
        } catch (Throwable ignored) {
            return stripToPlain(stack);
        }
    }

    private static ItemStack sanitize(ItemStack stack, int depth, int[] budget) {
        if (stack == null || stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        if (!tooBig(stack)) {
            return stack;
        }
        if (budget[0]-- <= 0 || depth >= MAX_DEPTH) {
            // 预算用尽或嵌套过深：直接丢掉内容，只留本体
            ItemStack stripped = stack.copy();
            stripped.remove(DataComponents.CONTAINER);
            return tooBig(stripped) ? stripToPlain(stripped) : stripped;
        }
        ItemStack copy = stack.copy();
        ItemContainerContents contents = copy.get(DataComponents.CONTAINER);
        if (contents == null || contents.equals(ItemContainerContents.EMPTY)) {
            // 没有容器内容却还是超限：去掉自定义数据兜底，再不行就退回一个空物品
            copy.remove(DataComponents.CUSTOM_DATA);
            copy.remove(DataComponents.ENTITY_DATA);
            copy.remove(DataComponents.BLOCK_ENTITY_DATA);
            copy.remove(DataComponents.BUCKET_ENTITY_DATA);
            return tooBig(copy) ? stripToPlain(copy) : copy;
        }
        NonNullList<ItemStack> slots = readSlots(copy);
        if (slots == null) {
            return stripToPlain(copy);
        }
        for (int index = 0; index < slots.size(); index++) {
            ItemStack inner = slots.get(index);
            if (inner.isEmpty() || !tooBig(inner)) {
                continue;
            }
            slots.set(index, sanitize(inner, depth + 1, budget));
            if (budget[0] <= 0) {
                break;
            }
        }
        writeSlots(copy, slots);
        int guard = 0;
        int maxGuard = slots.size() + 1;
        while (guard++ < maxGuard && tooBig(copy)) {
            NonNullList<ItemStack> current = readSlots(copy);
            if (current == null) {
                break;
            }
            int last = -1;
            for (int index = current.size() - 1; index >= 0; index--) {
                if (!current.get(index).isEmpty()) {
                    last = index;
                    break;
                }
            }
            if (last < 0) {
                break;
            }
            current.set(last, ItemStack.EMPTY);
            writeSlots(copy, current);
        }
        if (tooBig(copy)) {
            copy.remove(DataComponents.CONTAINER);
            if (tooBig(copy)) {
                return stripToPlain(copy);
            }
        }
        return copy;
    }

    private static NonNullList<ItemStack> readSlots(ItemStack stack) {
        ItemContainerContents contents = stack.get(DataComponents.CONTAINER);
        if (contents == null || contents.equals(ItemContainerContents.EMPTY)) {
            return null;
        }
        NonNullList<ItemStack> slots = NonNullList.withSize(contents.size(), ItemStack.EMPTY);
        contents.copyInto(slots);
        return slots;
    }
}
