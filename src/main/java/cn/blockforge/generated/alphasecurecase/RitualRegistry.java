package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/** 血红色粉笔与 5×5 仪式圈的注册。 */
public final class RitualRegistry {
    public static final ResourceKey<Item> BLOOD_CHALK_KEY =
            ResourceKey.create(Registries.ITEM, ModRegistry.id("blood_chalk"));
    public static final ResourceKey<Block> RITUAL_CIRCLE_KEY =
            ResourceKey.create(Registries.BLOCK, ModRegistry.id("ritual_circle"));

    public static final RitualCircleBlock RITUAL_CIRCLE = Registry.register(
            BuiltInRegistries.BLOCK, RITUAL_CIRCLE_KEY,
            new RitualCircleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_RED)
                    .noCollision()
                    .noOcclusion()
                    .replaceable()
                    .instabreak()
                    .noLootTable()
                    .sound(SoundType.WOOL)
                    .pushReaction(PushReaction.POPPED)
                    .lightLevel(state -> state.getValue(RitualCircleBlock.CHARGED) ? 8 : 2)
                    .setId(RITUAL_CIRCLE_KEY)));

    public static final BlockEntityType<RitualCircleBlockEntity> RITUAL_CIRCLE_BLOCK_ENTITY =
            Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, ModRegistry.id("ritual_circle"),
                    FabricBlockEntityTypeBuilder.create(RitualCircleBlockEntity::new, RITUAL_CIRCLE).build());

    public static final BloodChalkItem BLOOD_CHALK = Registry.register(
            BuiltInRegistries.ITEM, BLOOD_CHALK_KEY,
            new BloodChalkItem(new Item.Properties()
                    .stacksTo(1)
                    .durability(32)
                    .rarity(Rarity.UNCOMMON)
                    .setId(BLOOD_CHALK_KEY)));

    private RitualRegistry() {
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }
}
