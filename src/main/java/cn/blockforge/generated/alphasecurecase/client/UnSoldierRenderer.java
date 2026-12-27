package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import cn.blockforge.generated.alphasecurecase.UnHelmetItem;
import cn.blockforge.generated.alphasecurecase.UnSoldierEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

/**
 * 中立 UN 士兵的渲染器：和拾荒者一样借用玩家同款的 64×64 人形皮肤布局和姿势，
 * 胸甲槽里的防弹胸挂走烘焙好的低模（见 {@link ScavengerChestRigLayer}），
 * 头盔槽里的 UN 头盔也走低模（见 {@link UnHelmetLayer}）。
 */
public class UnSoldierRenderer
        extends HumanoidMobRenderer<UnSoldierEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            GeneratedMod.MOD_ID, "textures/entity/un_soldier.png");

    public UnSoldierRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new ScavengerChestRigLayer(this));
        this.addLayer(new UnHelmetLayer(this));
    }

    @Override
    public HumanoidRenderState createRenderState() {
        return new HumanoidRenderState();
    }

    @Override
    public Identifier getTextureLocation(HumanoidRenderState state) {
        return TEXTURE;
    }

    /** 主手拿着枪时摆出端枪瞄准的姿势（沿用原版双手持弩的姿势），其余照常。 */
    @Override
    protected HumanoidModel.ArmPose getArmPose(UnSoldierEntity entity, HumanoidArm arm) {
        if (arm == entity.getMainArm() && UnSoldierEntity.holdsGun(entity.getMainHandItem())) {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }
        return super.getArmPose(entity, arm);
    }

    @Override
    public void extractRenderState(UnSoldierEntity entity, HumanoidRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        if (!(state instanceof BackpackRenderStateAccess access)) {
            return;
        }
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        access.alphaSecureCase$setChestRigItem(chest.getItem() instanceof ChestRigItem ? chest.getItem() : null);
        ItemStack head = entity.getItemBySlot(EquipmentSlot.HEAD);
        access.alphaSecureCase$setHelmetItem(head.getItem() instanceof UnHelmetItem ? head.getItem() : null);
    }
}
