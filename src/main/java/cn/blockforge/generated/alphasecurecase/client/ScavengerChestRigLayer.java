package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.ChestRigRegistry;
import cn.blockforge.generated.alphasecurecase.ItemMount;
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
 * 把拾荒者胸甲槽里的防弹胸挂模型穿在其躯干上。
 * 变换与玩家侧的 ChestRigRenderLayer 完全一致：玩家皮肤布局与人形模型躯干坐标相同，
 * 缩放和贴背位置仍由胸挂数据文件里的 mount 字段决定。
 *
 * <p>和玩家侧的区别是这里画的是烘焙时留好的<b>低模</b>（见 {@link MeshUnbakedModel#lowDetailFor}）：
 * 一件胸挂的完整模型有两三千面、最大的上万面，拾荒者又常常成伙出现，
 * 逐帧把整份网格提交上去会把帧率拉垮；低模只有三百来个面，贴图和挂载位置不变，
 * 远处看还是那件胸挂，每帧的顶点量却降了两个数量级。</p>
 */
public class ScavengerChestRigLayer
        extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
    // 与玩家侧一致：躯干后表面 0.125 加衣物外层间隙
    private static final float BACK_Z = 0.140625F;
    /** 低模没有着色层，也不附魔，提交时给空染色表、不画附魔光效。 */
    private static final int[] NO_TINTS = ItemStackRenderState.LayerRenderState.EMPTY_TINTS;

    public ScavengerChestRigLayer(RenderLayerParent<HumanoidRenderState,
            HumanoidModel<HumanoidRenderState>> renderer) {
        super(renderer);
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light,
                       HumanoidRenderState state, float yRot, float xRot) {
        if (state.isInvisible || !(state instanceof BackpackRenderStateAccess access)) {
            return;
        }
        Item rig = access.alphaSecureCase$getChestRigItem();
        if (!(rig instanceof ChestRigItem)) {
            return;
        }
        MeshUnbakedModel.LowDetail mesh = MeshUnbakedModel.lowDetailFor(rig);
        if (mesh == null || mesh.isEmpty()) {
            return;
        }
        HumanoidModel<HumanoidRenderState> model = this.getParentModel();
        poseStack.pushPose();
        model.root().translateAndRotate(poseStack);
        model.body.translateAndRotate(poseStack);
        ItemMount mount = ChestRigRegistry.mountOf(rig);
        float scale = mount.scale();
        float centerZ;
        if (mount.fixedCenterZ()) {
            centerZ = mount.centerZ();
        } else if (mount.hasAnchorZ()) {
            centerZ = BACK_Z - mount.anchorZ() * scale;
        } else {
            // 低模顶点和完整模型一样是 0..1 的未居中坐标，玩家侧拿到的是居中后的包围盒，
            // 这里同样先减掉半个方块，两种画法贴背位置才一致。
            centerZ = BACK_Z - (mesh.maxZ() - 0.5F) * scale;
        }
        poseStack.translate(mount.centerX(), mount.centerY(), centerZ);
        poseStack.rotateDegrees(Axis.ZP, 180.0F);
        poseStack.scale(scale, scale, scale);
        // 物品模型坐标是 0..1，玩家侧通过 ItemTransform.NO_TRANSFORM.apply 把模型居中到原点，
        // 直接 submitItem 不会做这一步，少了它整件胸挂会偏出半格，这里手动补上同样的平移。
        poseStack.translate(-0.5F, -0.5F, -0.5F);
        // 直接提交烘焙好的低模：不用每帧重建物品渲染状态，也不带物品模型的姿态变换
        collector.submitItem(poseStack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY,
                state.outlineColor, NO_TINTS, mesh.quads(), ItemStackRenderState.FoilType.NONE);
        poseStack.popPose();
    }
}
