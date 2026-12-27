package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 余烬携行的创造模式物品栏：只有一个自定义页签「余烬携行」，页签内部再按
 * 安全箱 → 背包 → 防弹胸挂 → 杂项 分成四段。
 * 数据文件（含附加包）加载出来的背包和胸挂会按 order 字段自动排进对应那一段。
 * 每段前面放一块改名的灰玻璃板当分段标记：它只在本页签显示（不塞进搜索页签），
 * 客户端界面（CreativeSectionBanners）会把这块标记换成占满一整行的横幅，
 * 横幅的贴图固定取 textures/gui/section_&lt;key&gt;.png，标题就是标记的名字。
 */
public final class ModCreativeTabs {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    public static final ResourceKey<CreativeModeTab> MAIN = ResourceKey.create(
            Registries.CREATIVE_MODE_TAB, ModRegistry.id("main"));

    /** 页签内四个分段的顺序，客户端按这个顺序生成标题和横幅贴图路径。 */
    public static final List<String> SECTION_KEYS = List.of("cases", "backpacks", "chest_rigs", "misc");

    /** 分段标题的语言键，同时也是分段标记物品的自定义名字。 */
    public static String sectionTitleKey(String key) {
        return "itemGroup.alpha_secure_case.section." + key;
    }

    private ModCreativeTabs() {
    }

    /** 本页签注册后的实例：客户端界面靠它判断当前选中的是不是「余烬携行」。 */
    public static CreativeModeTab mainTab() {
        return BuiltInRegistries.CREATIVE_MODE_TAB.getValue(MAIN);
    }

    /** 传进来的页签是不是本模组的「余烬携行」：先比实例，再比注册键，同步来的实例也能认出来。 */
    public static boolean isMainTab(CreativeModeTab tab) {
        if (tab == null) {
            return false;
        }
        if (tab == mainTab()) {
            return true;
        }
        return MAIN.equals(BuiltInRegistries.CREATIVE_MODE_TAB.getResourceKey(tab).orElse(null));
    }

    public static void init() {
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, MAIN,
                FabricCreativeModeTab.builder()
                        .title(Component.translatable("itemGroup.alpha_secure_case.main"))
                        .icon(() -> new ItemStack(ModRegistry.starterCase().item()))
                        .displayItems((parameters, output) -> addAll(output))
                        .build());
    }

    /** 整个页签的内容，顺序就是 安全箱 → 背包 → 防弹胸挂 → 杂项。 */
    private static void addAll(CreativeModeTab.Output output) {
        Set<Item> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<String> headers = new LinkedHashSet<>();

        section(output, headers, sectionTitleKey("cases"));
        addCases(output, seen);

        section(output, headers, sectionTitleKey("backpacks"));
        addBackpacks(output, seen);

        section(output, headers, sectionTitleKey("chest_rigs"));
        addChestRigs(output, seen);

        section(output, headers, sectionTitleKey("misc"));
        addMisc(output, seen);
    }

    /** 安全箱段：按格数从小到大排，Alpha 在最前，正好是升级顺序。 */
    private static void addCases(CreativeModeTab.Output output, Set<Item> seen) {
        List<SecureCaseDefinition> sorted = new ArrayList<>(ModRegistry.cases());
        sorted.sort((a, b) -> {
            int bySize = Integer.compare(a.slots(), b.slots());
            return bySize != 0 ? bySize : a.name().compareTo(b.name());
        });
        for (SecureCaseDefinition definition : sorted) {
            accept(output, seen, definition.item());
        }
    }

    /** 背包段：数据文件里的 order 字段决定顺序，附加包写的背包也按这个排进来。 */
    private static void addBackpacks(CreativeModeTab.Output output, Set<Item> seen) {
        for (BackpackDefinition definition : BackpackRegistry.definitions()) {
            accept(output, seen, definition.item());
        }
    }

    /** 防弹胸挂段：先是数据文件注册出来的胸挂，后面跟数据文件注册出来的防弹插板。 */
    private static void addChestRigs(CreativeModeTab.Output output, Set<Item> seen) {
        for (ChestRigDefinition definition : ChestRigRegistry.definitions()) {
            accept(output, seen, definition.item());
        }
        for (PlateDefinition definition : ChestRigRegistry.plateDefinitions()) {
            accept(output, seen, definition.item());
        }
    }

    /** 杂项段：仪式粉笔、DSP 收发器、UN 呼号电话、针剂包、附加包教程书、UN 头盔、UN 特派团身份牌、野外生成开关、敌对拾荒者与中立 UN 士兵的刷怪蛋。 */
    private static void addMisc(CreativeModeTab.Output output, Set<Item> seen) {
        accept(output, seen, RitualRegistry.BLOOD_CHALK);
        accept(output, seen, DspRadioItem.INSTANCE);
        accept(output, seen, UnFieldPhoneItem.INSTANCE);
        accept(output, seen, PouchRegistry.INJECTOR_POUCH);
        accept(output, seen, AddonGuideRegistry.GUIDE);
        accept(output, seen, UnHelmetItem.INSTANCE);
        accept(output, seen, UnMissionBadgeItem.INSTANCE);
        accept(output, seen, SpawnSwitchItem.INSTANCE);
        accept(output, seen, ScavengerRegistry.SPAWN_EGG);
        accept(output, seen, UnSoldierRegistry.SPAWN_EGG);
    }

    /**
     * 一段的分段标记：一块改名成「安全箱」的灰色染色玻璃板。
     * 只加进本页签（PARENT_TAB_ONLY），搜索页签里不会多出一堆玻璃板；
     * 客户端会把这块玻璃板从列表里摘掉、换成占满一整行的分组横幅，所以玩家看不到它。
     * 原版按「物品 + 组件」判重，四块名字不同的玻璃板互不冲突，不会触发重复添加的崩溃。
     */
    private static void section(CreativeModeTab.Output output, Set<String> headers, String titleKey) {
        if (!headers.add(titleKey)) {
            return;
        }
        ItemStack stack = new ItemStack(Items.STAINED_GLASS_PANE.gray());
        stack.set(DataComponents.CUSTOM_NAME, Component.translatable(titleKey).withStyle(ChatFormatting.GRAY));
        output.accept(stack, CreativeModeTab.TabVisibility.PARENT_TAB_ONLY);
    }

    /**
     * 同一个物品在一个页签里只加一次：原版创造物品栏里重复添加同一种物品会直接抛异常把界面弄崩，
     * 这里统一挡掉，数据文件写重了也最多是少显示一个，不会崩客户端。
     */
    private static void accept(CreativeModeTab.Output output, Set<Item> seen, Item item) {
        if (item == null) {
            return;
        }
        if (!seen.add(item)) {
            LOGGER.warn("物品 {} 已经在创造页签里了，跳过重复添加",
                    BuiltInRegistries.ITEM.getKey(item));
            return;
        }
        output.accept(item);
    }
}
