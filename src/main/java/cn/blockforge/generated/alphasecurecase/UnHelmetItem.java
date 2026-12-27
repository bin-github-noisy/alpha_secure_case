package cn.blockforge.generated.alphasecurecase;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.equipment.Equippable;

/**
 * UN 维和头盔：戴在头盔槽里的实体头盔，外形来自 Upload 的 UN 头盔 bbmodel（烘焙成网格模型）。
 *
 * <p>模型不在原版盔甲层里画：物品没有设置 Equippable.assetId，
 * 原版的 {@code HumanoidArmorLayer} 因此跳过它，改由
 * {@link cn.blockforge.generated.alphasecurecase.client.UnHelmetRenderLayer}（玩家）和
 * {@link cn.blockforge.generated.alphasecurecase.client.UnHelmetLayer}（UN 士兵）按头盔槽里的物品提交网格模型，
 * 与防弹胸挂的穿法保持一致。</p>
 *
 * <p>佩戴时模型挂在人形模型的头部骨骼上：头部方块 8×8×8 像素、中心在颈部枢轴上方 4 像素。
 * 物品模型是按「最长边归一化到 16 像素」烘焙的，而最长边其实是含下巴带的前后深度，
 * 盔壳只占其中 14.6×9.3×16 个归一化单位；要罩住 8 像素见方的头，
 * 得按 {@link #WORN_SCALE} 缩到约 11.4 像素宽、7.3 像素高（左右各溢出 1.7 像素、
 * 盔顶高出头顶几像素），才像戴了一顶真正的头盔。</p>
 *
 * <p>纵向位置在头部中心再往上抬 2 像素（{@link #WORN_CENTER_Y}）：
 * 盔壳下缘停在眉毛上方，让皮肤上画的眼睛、鼻子、嘴从头盔面窗里露出来——
 * 用 tools/preview_un_soldier_face.py 按皮肤 texel 逐格核对过遮挡，
 * 再往下一格就会正好糊住整条眼带。</p>
 */
public class UnHelmetItem extends Item {
    /**
     * 戴在头上时模型相对物品模型坐标的缩放。
     *
     * <p>盔壳归一化尺寸 14.62（宽）× 9.33（高）× 16（深），乘上本系数后就是佩戴像素尺寸：
     * 0.635 时只有 9.28×5.92×10.16 像素，比 8×8×8 的头大不了多少，看着像顶小帽子；
     * 取 0.78 让盔壳到 11.4×7.3×12.5 像素，两侧和后面都能明显压住头。</p>
     */
    public static final float WORN_SCALE = 0.78F;
    /**
     * 头盔模型中心在头部局部坐标里的纵向位置（方块，颈部枢轴为 0，头部中心在 -0.25）。
     * 头部骨骼局部坐标 y 向下，取 -0.375 即把盔壳从头部正中再上抬 2 像素，
     * 盔沿落在眉毛上方、露出皮肤上画的脸。
     */
    public static final float WORN_CENTER_Y = -0.375F;
    /** 盔壳提供的护甲值。 */
    public static final double ARMOR = 2.0;
    /** 盔壳提供的韧性。 */
    public static final double TOUGHNESS = 1.0;
    /** 头盔耐久。 */
    public static final int DURABILITY = 275;

    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ModRegistry.id("un_helmet"));
    public static final UnHelmetItem INSTANCE = Registry.register(
            BuiltInRegistries.ITEM, KEY, new UnHelmetItem(new Item.Properties()
                    .stacksTo(1)
                    .rarity(Rarity.RARE)
                    .durability(DURABILITY)
                    .repairable(Items.IRON_INGOT)
                    .enchantable(10)
                    .setId(KEY)
                    // 只设置槽位与音效，不设置 assetId：原版盔甲层会自动跳过，改由本模组的网格渲染层绘制
                    .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.HEAD)
                            .setEquipSound(SoundEvents.ARMOR_EQUIP_IRON)
                            .setSwappable(true)
                            .setDispensable(true)
                            .setEquipOnInteract(true)
                            .setDamageOnHurt(true)
                            .build())
                    .attributes(ItemAttributeModifiers.builder()
                            .add(Attributes.ARMOR,
                                    new AttributeModifier(ModRegistry.id("un_helmet_armor"), ARMOR,
                                            AttributeModifier.Operation.ADD_VALUE),
                                    EquipmentSlotGroup.HEAD)
                            .add(Attributes.ARMOR_TOUGHNESS,
                                    new AttributeModifier(ModRegistry.id("un_helmet_toughness"), TOUGHNESS,
                                            AttributeModifier.Operation.ADD_VALUE),
                                    EquipmentSlotGroup.HEAD)
                            .build())));

    public UnHelmetItem(Properties properties) {
        super(properties);
    }

    /** 在 onInitialize 里调用一次，触发上面的静态字段注册。 */
    public static void init() {
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_helmet_usage")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("tooltip.alpha_secure_case.un_helmet_remark")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }
}
