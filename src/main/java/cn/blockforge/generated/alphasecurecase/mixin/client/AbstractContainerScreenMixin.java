package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.ScreenLayoutAccess;
import cn.blockforge.generated.alphasecurecase.client.CreativeSectionBanners;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 暴露界面的 leftPos / topPos，并允许调整背包界面宽高以容纳安全箱面板。 */
@Mixin(AbstractContainerScreen.class)
public abstract class AbstractContainerScreenMixin implements ScreenLayoutAccess {
    @Shadow
    @Final
    @Mutable
    protected int imageWidth;

    @Shadow
    @Final
    @Mutable
    protected int imageHeight;

    @Shadow
    protected int leftPos;

    @Shadow
    protected int topPos;

    @Override
    public int alphaSecureCase$leftPos() {
        return this.leftPos;
    }

    @Override
    public int alphaSecureCase$topPos() {
        return this.topPos;
    }

    @Override
    public int alphaSecureCase$imageHeight() {
        return this.imageHeight;
    }

    @Override
    public void alphaSecureCase$setImageWidth(int width) {
        this.imageWidth = width;
    }

    @Override
    public void alphaSecureCase$setImageHeight(int height) {
        this.imageHeight = height;
    }

    @Override
    public void alphaSecureCase$setLeftPos(int leftPos) {
        this.leftPos = leftPos;
    }

    /**
     * 物品格和悬停高亮都画完之后（extractContents 结束、坐标平移已弹回）再补上创造物品栏的分组横幅，
     * 横幅正好盖住自己那一整行的空槽位和悬停高亮。其他界面里这个方法什么也不做。
     */
    @Inject(method = "extractContents", at = @At("RETURN"))
    private void alphaSecureCase$drawSectionBanners(GuiGraphicsExtractor gui, int mouseX, int mouseY, float partialTick,
                                                    CallbackInfo ci) {
        CreativeSectionBanners.draw(gui, (AbstractContainerScreen<?>) (Object) this);
    }
}
