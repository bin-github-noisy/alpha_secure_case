package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.UnHelmetItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.Item;

/**
 * 把玩家头盔槽里的 UN 头盔网格模型戴在头上，跟随头部姿势转动。
 *
 * <p>变换与胸挂渲染层同源：头部骨骼坐标 y 向下（颈部枢轴为 0、头顶在 -0.5 方块），
 * 物品模型的 y 向上，所以绕 Z 轴转 180 度再把模型中心挪到头部中心
 * （{@link UnHelmetItem#WORN_CENTER_Y}），按 {@link UnHelmetItem#WORN_SCALE} 缩放。
 * 模型正面朝 -Z，与玩家脸部一致，不需要额外转向。</p>
 */
public class UnHelmetRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public UnHelmetRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       AvatarRenderState avatarState, float yRot, float xRot) {
        if (avatarState.isInvisible) {
            return;
        }
        if (!(avatarState instanceof BackpackRenderStateAccess access)) {
            return;
        }
        Item helmet = access.alphaSecureCase$getHelmetItem();
        if (!(helmet instanceof UnHelmetItem)) {
            return;
        }
        ItemStackRenderState itemState = access.alphaSecureCase$getHelmetRenderState();
        if (itemState.isEmpty()) {
            return;
        }
        PlayerModel model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.head.translateAndRotate(poseStack);
        poseStack.translate(0.0F, UnHelmetItem.WORN_CENTER_Y, 0.0F);
        poseStack.rotateDegrees(Axis.ZP, 180.0F);
        float scale = UnHelmetItem.WORN_SCALE;
        poseStack.scale(scale, scale, scale);
        itemState.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, avatarState.outlineColor);
        poseStack.popPose();
    }
}
