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
 * 敌对拾荒者的实体类型、属性与刷怪蛋注册，并把它加进主世界各生物群系的敌对生物刷怪表。
 */
public final class ScavengerRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);

    /**
     * 拾荒者的刷怪权重与单次成群数量：野外 2~3 人一伙。
     *
     * <p>权重以前是 8、每次 1~2 只，改成 2~4 只一伙时一度把权重降到 4 来"保持总密度不变"，
     * 结果在装了其他怪物模组（hbm、taczexpands 等）的整合包里，主世界敌对生物刷怪池的总权重
     * 本来就大，再砍一半，拾荒者基本抽不到——野外根本见不到人。
     * 于是权重抬起来，但抬到 60 又太密（白天露天只有拾荒者能刷，刷怪额度全落到它头上），
     * 之后一路收到 30、15，现在继续降到 {@link #SPAWN_WEIGHT}：一伙从 2~4 只缩到 2~3 只，
     * 权重只对着 15 砍了不到一半（不像当年砍到 4 那样直接查无此人，还抽得到），
     * 真正压数量的另一个大头是 {@code ScavengerEntity#checkSpawnRules} 里的局部密度闸门
     * （现在是 60 格内最多 3 只，见那里的说明）。</p>
     */
    private static final int SPAWN_WEIGHT = 8;
    private static final int SPAWN_MIN_GROUP = 2;
    private static final int SPAWN_MAX_GROUP = 3;

    public static final ResourceKey<EntityType<?>> SCAVENGER_KEY = ResourceKey.create(
            Registries.ENTITY_TYPE, ModRegistry.id("scavenger"));
    public static final EntityType<ScavengerEntity> SCAVENGER = Registry.register(
            BuiltInRegistries.ENTITY_TYPE, SCAVENGER_KEY,
            EntityType.Builder.of(ScavengerEntity::new, MobCategory.MONSTER)
                    .sized(0.6F, 1.95F)
                    .eyeHeight(1.74F)
                    .clientTrackingRange(8)
                    .notInPeaceful()
                    .noLootTable()
                    .build(SCAVENGER_KEY));

    public static final ResourceKey<Item> SPAWN_EGG_KEY = ResourceKey.create(
            Registries.ITEM, ModRegistry.id("scavenger_spawn_egg"));
    public static final Item SPAWN_EGG = Registry.register(
            BuiltInRegistries.ITEM, SPAWN_EGG_KEY,
            new SpawnEggItem(new Item.Properties().setId(SPAWN_EGG_KEY).spawnEgg(SCAVENGER)));

    private ScavengerRegistry() {
    }

    /** 在 onInitialize 里、胸挂注册之后调用：胸挂数据要先加载好，拾荒者才配得上装备。 */
    public static void init() {
        FabricDefaultAttributeRegistry.register(SCAVENGER, ScavengerEntity.createAttributes());
        // 主世界的陆地上才刷：海洋和河流里不刷，免得拾荒者泡在水里
        Predicate<BiomeSelectionContext> overworldLand = biome ->
                BiomeSelectors.foundInOverworld().test(biome)
                        && !biome.hasTag(BiomeTags.IS_OCEAN)
                        && !biome.hasTag(BiomeTags.IS_RIVER);
        BiomeModifications.addSpawn(overworldLand, MobCategory.MONSTER,
                SCAVENGER, SPAWN_WEIGHT, SPAWN_MIN_GROUP, SPAWN_MAX_GROUP);
        LOGGER.info("Registered hostile scavenger {} with spawn weight {} ({}~{} per group)",
                SCAVENGER_KEY.identifier(), SPAWN_WEIGHT, SPAWN_MIN_GROUP, SPAWN_MAX_GROUP);
    }
}
