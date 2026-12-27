package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.ChestRigRegistry;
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
 * 把穿在胸甲槽里的防弹胸挂模型穿在玩家躯干上，跟随角色姿势。
 * 模型正面朝 -Z、头顶朝 +Y；玩家躯干坐标 y 向下（0 为肩、0.75 方块为腰），
 * 所以绕 Z 轴 180 度翻转 y（z 保持向前），后片贴后背，前片与弹匣袋朝胸前突出。
 * 坐标单位是方块，模型烘焙后最长边 16 像素 = 1 方块，居中在原点。
 * 每件胸挂的缩放和贴背位置不再写死在代码里，改由数据文件里的 mount 字段决定
 * （见 ChestRigRegistry.mountOf 和内置教程）。
 */
public class ChestRigRenderLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
    // 玩家后背表面在 z≈+0.140625（躯干后表面 0.125 加衣物外层间隙）。
    private static final float BACK_Z = 0.140625F;

    public ChestRigRenderLayer(RenderLayerParent<AvatarRenderState, PlayerModel> renderer) {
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
        Item rig = access.alphaSecureCase$getChestRigItem();
        if (!(rig instanceof ChestRigItem)) {
            return;
        }
        ItemStackRenderState itemState = access.alphaSecureCase$getChestRigRenderState();
        if (itemState.isEmpty()) {
            return;
        }
        PlayerModel model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.body.translateAndRotate(poseStack);
        ItemMount mount = ChestRigRegistry.mountOf(rig);
        float scale = mount.scale();
        float centerZ;
        if (mount.fixedCenterZ()) {
            // 数据里直接给了模型中心 z 偏移（如前后袋内腔居中的模型）。
            centerZ = mount.centerZ();
        } else if (mount.hasAnchorZ()) {
            // 模型中心 z = 后背表面 - 贴背锚点归一化偏移 * 缩放
            centerZ = BACK_Z - mount.anchorZ() * scale;
        } else {
            // 没给锚点：按模型包围盒最靠后的点贴背。
            centerZ = BACK_Z - (float) itemState.getModelBoundingBox().maxZ * scale;
        }
        poseStack.translate(mount.centerX(), mount.centerY(), centerZ);
        poseStack.rotateDegrees(Axis.ZP, 180.0F);
        poseStack.scale(scale, scale, scale);
        itemState.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, avatarState.outlineColor);
        poseStack.popPose();
    }
}
