package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.BackpackRegistry;
import cn.blockforge.generated.alphasecurecase.ItemMount;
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
 * 把背包模型贴在玩家躯干上，跟随角色姿势。
 * 每只背包的缩放、纵向中心、贴背锚点由数据文件里的 mount 字段决定
 * （见 BackpackRegistry.mountOf 和内置教程），代码里不再按物品写死。
 */
public class BackpackRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public BackpackRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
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
        ItemStackRenderState itemState = access.alphaSecureCase$getBackpackRenderState();
        if (itemState.isEmpty()) {
            return;
        }
        PlayerModel model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.body.translateAndRotate(poseStack);
        Item backpack = access.alphaSecureCase$getBackpackItem();
        ItemMount mount = BackpackRegistry.mountOf(backpack);
        float scale = mount.scale();
        // 没写 anchor_z 时用模型包围盒最靠后的点贴背。
        float mountZ = mount.hasAnchorZ() ? mount.anchorZ() : (float) itemState.getModelBoundingBox().maxZ;
        // 躯干坐标向下为 +Y、向后为 +Z；物品状态已经自动居中。
        float back = avatarState.chestEquipment.isEmpty() ? 0.140625F : 0.1953125F;
        poseStack.translate(mount.centerX(), mount.centerY(), back + mountZ * scale);
        poseStack.rotateDegrees(Axis.XP, 180.0F);
        poseStack.scale(scale, scale, scale);
        itemState.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, avatarState.outlineColor);
        poseStack.popPose();
    }
}
