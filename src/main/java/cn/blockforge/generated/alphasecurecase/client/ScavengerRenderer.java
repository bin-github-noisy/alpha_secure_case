package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import cn.blockforge.generated.alphasecurecase.ScavengerEntity;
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
 * 敌对拾荒者的渲染器：借用玩家同款的 64×64 人形皮肤布局和姿势，
 * 再挂一层把胸甲槽里的防弹胸挂穿在身上。
 */
public class ScavengerRenderer
        extends HumanoidMobRenderer<ScavengerEntity, HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(
            GeneratedMod.MOD_ID, "textures/entity/scavenger.png");

    public ScavengerRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        this.addLayer(new ScavengerChestRigLayer(this));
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
    protected HumanoidModel.ArmPose getArmPose(ScavengerEntity entity, HumanoidArm arm) {
        if (arm == entity.getMainArm() && ScavengerEntity.holdsGun(entity.getMainHandItem())) {
            return HumanoidModel.ArmPose.CROSSBOW_HOLD;
        }
        return super.getArmPose(entity, arm);
    }

    /**
     * 拾荒者胸甲槽里的防弹胸挂只记下是哪一件，不逐帧解析成物品模型：
     * 胸挂模型动辄几千上万面，几十只拾荒者一起解析、一起提交会把帧率拖垮，
     * 这里改由 {@link ScavengerChestRigLayer} 提交烘焙时留好的低模（见 {@link MeshUnbakedModel#lowDetailFor}）。
     */
    @Override
    public void extractRenderState(ScavengerEntity entity, HumanoidRenderState state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        if (!(state instanceof BackpackRenderStateAccess access)) {
            return;
        }
        ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        access.alphaSecureCase$setChestRigItem(chest.getItem() instanceof ChestRigItem ? chest.getItem() : null);
    }
}
