package cn.blockforge.generated.alphasecurecase;

import java.util.function.Predicate;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectionContext;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.SpawnEggItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 中立 UN 士兵的实体类型、属性与刷怪蛋注册，并把它加进主世界各生物群系的刷怪表。
 *
 * <p>刷怪权重、成群数量和局部密度闸门都<b>和拾荒者完全一致</b>（见
 * {@code ScavengerRegistry} 与 {@link UnSoldierEntity}）：以前按"中立单位是稀客"的思路
 * 把权重压到拾荒者的一半、一伙只出 1 只、64 格内只留 1 个，结果野外基本碰不到 UN 小队；
 * 玩家要求两者的刷新几率相同，于是这里直接对齐拾荒者的数值。</p>
 */
public final class UnSoldierRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    /**
     * UN 士兵的刷怪权重与单次成群数量：与拾荒者相同（权重 8、一伙 2~3 只），
     * 局部密度闸门也照抄拾荒者的 {@code 60 格内最多 3 只}。
     */
    private static final int SPAWN_WEIGHT = 8;
    private static final int SPAWN_MIN_GROUP = 2;
    private static final int SPAWN_MAX_GROUP = 3;

    public static final ResourceKey<EntityType<?>> UN_SOLDIER_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, ModRegistry.id("un_soldier"));
    public static final EntityType<UnSoldierEntity> UN_SOLDIER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, UN_SOLDIER_KEY,
            EntityType.Builder.of(UnSoldierEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .eyeHeight(1.74F)
                    .clientTrackingRange(8)
                    .notInPeaceful()
                    .noLootTable()
                    .build(UN_SOLDIER_KEY));

    public static final ResourceKey<Item> SPAWN_EGG_KEY = ResourceKey.create(
            Registries.ITEM, ModRegistry.id("un_soldier_spawn_egg"));
    public static final Item SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM, SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(SPAWN_EGG_KEY).spawnEgg(UN_SOLDIER)));

    private UnSoldierRegistry() {
    }

    /** 在 onInitialize 里、胸挂注册之后调用：胸挂数据要先加载好，UN 士兵才配得上装备。 */
    public static void init() {
        FabricDefaultAttributeRegistry.register(UN_SOLDIER, UnSoldierEntity.createAttributes());
        // 主世界的陆地上才刷：海洋和河流里不刷，免得士兵泡在水里
        Predicate<BiomeSelectionContext> overworldLand = biome ->
                BiomeSelectors.foundInOverworld().test(biome)
                        && !biome.hasTag(BiomeTags.IS_OCEAN)
                        && !biome.hasTag(BiomeTags.IS_RIVER);
        BiomeModifications.addSpawn(overworldLand, MobCategory.MONSTER,
                UN_SOLDIER, SPAWN_WEIGHT, SPAWN_MIN_GROUP, SPAWN_MAX_GROUP);
        LOGGER.info("Registered neutral UN soldier {} with spawn weight {} ({}~{} per group)",
                UN_SOLDIER_KEY.identifier(), SPAWN_WEIGHT, SPAWN_MIN_GROUP, SPAWN_MAX_GROUP);
    }
}
