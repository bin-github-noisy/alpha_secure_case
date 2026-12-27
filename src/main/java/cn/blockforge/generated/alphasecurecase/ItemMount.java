package cn.blockforge.generated.alphasecurecase;

/**
 * 物品模型挂在玩家身上的参数，来自数据 JSON 里的 mount 字段。
 * scale 是模型缩放，centerX / centerY / centerZ 是模型中心相对躯干的位置（方块），
 * anchorZ 是「贴背锚点」在归一化模型坐标里的偏移，fixedCenterZ 为 true 时直接用 centerZ 定位模型中心。
 * 五个字段都可以不写，缺省值见下面两个 DEFAULT。
 */
public record ItemMount(float scale, float centerX, float centerY, float anchorZ,
                        float centerZ, boolean fixedCenterZ) {
    /** anchorZ 用这个值表示「不指定锚点，按模型包围盒最靠后的点贴背」。 */
    public static final float AUTO_ANCHOR = Float.NaN;
    /** 背包缺省挂载参数：缩放 0.72，纵向中心 0.375，自动贴背。 */
    public static final ItemMount DEFAULT_BACKPACK =
            new ItemMount(0.72F, 0.0F, 0.375F, AUTO_ANCHOR, 0.0F, false);
    /** 胸挂缺省挂载参数：缩放 0.75，纵向中心 0.375，自动贴背。 */
    public static final ItemMount DEFAULT_CHEST_RIG =
            new ItemMount(0.75F, 0.0F, 0.375F, AUTO_ANCHOR, 0.0F, false);

    public boolean hasAnchorZ() {
        return !Float.isNaN(this.anchorZ);
    }
}
