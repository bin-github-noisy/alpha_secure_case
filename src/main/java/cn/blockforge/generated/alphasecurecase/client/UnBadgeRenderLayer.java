package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.UnMissionBadgeItem;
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
 * 把挂在玩家脖子上的 UN 特派团身份牌画到胸前，跟随躯干姿势。
 *
 * <p>坐标沿用胸挂渲染层那一套：躯干骨骼局部坐标 y 向下（肩线为 0、腰在 0.75 方块），
 * 物品模型 y 向上、正面朝 -Z，所以绕 Z 轴转 180 度把 y 翻过来，再按
 * {@link UnMissionBadgeItem#WORN_CENTER_Y} 挪到胸口正中（挂绳从脖子垂到胸口下缘）。</p>
 */
public class UnBadgeRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    public UnBadgeRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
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
        Item badge = access.alphaSecureCase$getBadgeItem();
        if (!(badge instanceof UnMissionBadgeItem)) {
            return;
        }
        ItemStackRenderState itemState = access.alphaSecureCase$getBadgeRenderState();
        if (itemState.isEmpty()) {
            return;
        }
        PlayerModel model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.body.translateAndRotate(poseStack);
        poseStack.translate(UnMissionBadgeItem.WORN_CENTER_X, UnMissionBadgeItem.WORN_CENTER_Y,
                UnMissionBadgeItem.WORN_CENTER_Z);
        poseStack.rotateDegrees(Axis.ZP, 180.0F);
        float scale = UnMissionBadgeItem.WORN_SCALE;
        poseStack.scale(scale, scale, scale);
        itemState.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, avatarState.outlineColor);
        poseStack.popPose();
    }
}
