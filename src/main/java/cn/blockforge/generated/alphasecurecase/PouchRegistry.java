package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

/** Medbrat 针剂包的注册：独立物品与独立界面，不进入安全箱数据表。 */
public final class PouchRegistry {
    public static final ResourceKey<Item> INJECTOR_POUCH_KEY =
            ResourceKey.create(Registries.ITEM, ModRegistry.id("injector_pouch"));

    public static final InjectorPouchItem INJECTOR_POUCH = Registry.register(
            BuiltInRegistries.ITEM, INJECTOR_POUCH_KEY,
            new InjectorPouchItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.UNCOMMON)
                    .setId(INJECTOR_POUCH_KEY)));

    private PouchRegistry() {
    }

    /** 在 onInitialize 里调用一次，触发物品注册并注册针剂包菜单类型。 */
    public static void init() {
        PouchMenu.init();
    }
}
