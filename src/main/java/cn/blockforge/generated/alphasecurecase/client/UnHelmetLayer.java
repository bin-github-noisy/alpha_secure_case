package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.UnHelmetItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;

/**
 * 把 UN 士兵头盔槽里的 UN 头盔模型戴在其头上。
 * 变换与玩家侧的 {@link UnHelmetRenderLayer} 完全一致
 * （颈部枢轴为 0、头部中心 -0.25 方块、缩放 {@link UnHelmetItem#WORN_SCALE}），
 * 区别是这里提交烘焙时留好的低模（见 {@link MeshUnbakedModel#lowDetailFor}），
 * 和拾荒者身上的胸挂低模同一套思路，省掉逐帧解析完整物品模型的开销。
 */
public class UnHelmetLayer extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    /** 低模没有着色层，也不附魔，提交时给空染色表、不画附魔光效。 */
    private static final int[] NO_TINTS = ItemStackRenderState.LayerRenderState.EMPTY_TINTS;

    public UnHelmetLayer(RenderLayerParent<HumanoidRenderState,
            HumanoidModel<HumanoidRenderState>> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       HumanoidRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !(state instanceof BackpackRenderStateAccess access)) {
            return;
        }
        Item helmet = access.alphaSecureCase$getHelmetItem();
        if (!(helmet instanceof UnHelmetItem)) {
            return;
        }
        MeshUnbakedModel.LowDetail mesh = MeshUnbakedModel.lowDetailFor(helmet);
        if (mesh == null || mesh.isEmpty()) {
            return;
        }
        HumanoidModel<HumanoidRenderState> model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.head.translateAndRotate(poseStack);
        poseStack.translate(0.0F, UnHelmetItem.WORN_CENTER_Y, 0.0F);
        poseStack.rotateDegrees(Axis.ZP, 180.0F);
        float scale = UnHelmetItem.WORN_SCALE;
        poseStack.scale(scale, scale, scale);
        // 低模顶点是 0..1 的未居中坐标，手动补上玩家侧 ItemTransform.NO_TRANSFORM 的居中平移
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        collector.submitItem(poseStack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                state.outlineColor, NO_TINTS, mesh.quads(), ItemStackRenderState.FoilType.NONE);
        poseStack.popPose();
    }
}
