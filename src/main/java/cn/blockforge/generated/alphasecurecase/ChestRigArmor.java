package cn.blockforge.generated.alphasecurecase;

import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * 防弹胸挂的动态防护：胸挂本身不带静态护甲属性，护甲值与韧性完全由胸甲槽里那件胸挂
 * 两块插板槽中的插板叠加决定（0 块 = 0，1 块 = 该插板数值，2 块 = 两块之和）。
 * 跟安全箱负重一样，每 tick 校正一次临时属性修饰符（客户端与服务端都调用），
 * 插板碎裂、取下或被换掉后立刻回到对应的防护值。
 */
public final class ChestRigArmor {
    private static final Identifier ARMOR_MODIFIER_ID = ModRegistry.id("chest_rig_armor");
    private static final Identifier TOUGHNESS_MODIFIER_ID = ModRegistry.id("chest_rig_toughness");

    private ChestRigArmor() {
    }

    /** 玩家与敌对拾荒者共用：按胸甲槽里胸挂的两块插板校正护甲与韧性。 */
    public static void apply(LivingEntity entity) {
        if (entity == null) {
            return;
        }
        ItemStack rig = entity.getItemBySlot(EquipmentSlot.CHEST);
        double armor = 0.0;
        double toughness = 0.0;
        if (rig.getItem() instanceof ChestRigItem) {
            armor = ChestRigItem.armorOf(rig);
            toughness = ChestRigItem.toughnessOf(rig);
        }
        applyModifier(entity, Attributes.ARMOR, ARMOR_MODIFIER_ID, armor);
        applyModifier(entity, Attributes.ARMOR_TOUGHNESS, TOUGHNESS_MODIFIER_ID, toughness);
    }

    private static void applyModifier(LivingEntity entity, Holder<Attribute> attribute,
                                     Identifier id, double amount) {
        AttributeInstance instance = entity.getAttribute(attribute);
        if (instance == null) {
            return;
        }
        AttributeModifier existing = instance.getModifier(id);
        if (amount <= 0.0) {
            if (existing != null) {
                instance.removeModifier(id);
            }
            return;
        }
        if (existing != null
                && existing.operation() == AttributeModifier.Operation.ADD_VALUE
                && Math.abs(existing.amount() - amount) < 1e-6) {
            return;
        }
        instance.addOrUpdateTransientModifier(new AttributeModifier(
                id, amount, AttributeModifier.Operation.ADD_VALUE));
    }
}
