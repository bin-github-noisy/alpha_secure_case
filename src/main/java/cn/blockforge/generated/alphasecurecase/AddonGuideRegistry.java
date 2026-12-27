package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * 内置的《数据驱动附加包教程》书：右键打开原版书本界面，
 * 里面写的是背包与防弹胸挂的数据文件格式、挂载参数和配套资源要求。
 * 每一页的正文放在语言键 book.alpha_secure_case.addon_guide.page1..PAGES 里。
 */
public final class AddonGuideRegistry {
    /** 教程书的页数。 */
    public static final int PAGES = 8;
    public static final ResourceKey<Item> GUIDE_KEY =
            ResourceKey.create(Registries.ITEM, ModRegistry.id("addon_guide"));

    public static final WrittenBookItem GUIDE = Registry.register(BuiltInRegistries.ITEM, GUIDE_KEY,
            new WrittenBookItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.RARE)
                    .setId(GUIDE_KEY)
                    .component(DataComponents.WRITTEN_BOOK_CONTENT, content())));

    private AddonGuideRegistry() {
    }

    /** 在 onInitialize 里调用一次，触发教程书物品注册。 */
    public static void init() {
        // 物品本身在类加载时就注册好了，这里只要确保类被加载一次。
    }

    private static WrittenBookContent content() {
        List<Filterable<Component>> pages = new ArrayList<>();
        for (int page = 1; page <= PAGES; page++) {
            pages.add(Filterable.passThrough(
                    Component.translatable("book.alpha_secure_case.addon_guide.page" + page)));
        }
        return new WrittenBookContent(
                Filterable.passThrough("数据驱动附加包教程"),
                "AutoMods", 0, pages, true);
    }
}
