package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ModRegistry;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** 背包右侧储物面板和独立安全箱界面共用的面板、槽位绘制。 */
public final class SecureCasePanelRenderer {
    /** 暗淡磨损的黄边框、紫底色、布满斑驳划痕与裂纹的面板九宫格贴图。 */
    private static final Identifier PANEL_TEXTURE = ModRegistry.id("textures/gui/secure_case_panel.png");
    private static final int TEXTURE_SIZE = 32;
    /** 贴图四边保留的边框厚度，中心为可平铺的斑驳底纹。 */
    private static final int BORDER = 4;
    private static final int TILE = TEXTURE_SIZE - BORDER * 2;
    /** 槽位底纹取贴图中心的一块紫色区域。 */
    private static final int SLOT_U = 5;
    private static final int SLOT_V = 5;
    private static final int SLOT_SIZE = 18;

    /** 磨损变暗的紫金界面配色的文字、描边与槽位颜色。 */
    public static final int COLOR_LABEL = 0xFFBFA06A;
    public static final int COLOR_OUTLINE = 0xFF12040E;
    public static final int COLOR_SLOT_DARK = 0xFF16041F;
    public static final int COLOR_SLOT_LIGHT = 0xFF48305C;
    public static final int COLOR_SLOT_SHADE = 0x8C000000;
    public static final int COLOR_LOCKED = 0x80000000;

    private SecureCasePanelRenderer() {
    }

    /** 用九宫格把黄框紫底贴图铺成任意尺寸的面板。 */
    public static void drawPanel(GuiGraphicsExtractor gui, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        if (width < BORDER * 2 || height < BORDER * 2) {
            return;
        }
        int innerWidth = width - BORDER * 2;
        int innerHeight = height - BORDER * 2;

        // 中心：斑驳划痕底纹按 24x24 平铺，四周不足一块的切掉多余部分
        for (int dy = 0; dy < innerHeight; dy += TILE) {
            int tileHeight = Math.min(TILE, innerHeight - dy);
            for (int dx = 0; dx < innerWidth; dx += TILE) {
                int tileWidth = Math.min(TILE, innerWidth - dx);
                blit(gui, left + BORDER + dx, top + BORDER + dy,
                        BORDER, BORDER, tileWidth, tileHeight);
            }
        }
        // 四条边：边框条带沿面板长度拉伸
        blitScaled(gui, left + BORDER, top, BORDER, 0, innerWidth, BORDER, TILE, BORDER);
        blitScaled(gui, left + BORDER, bottom - BORDER, BORDER, TEXTURE_SIZE - BORDER,
                innerWidth, BORDER, TILE, BORDER);
        blitScaled(gui, left, top + BORDER, 0, BORDER, BORDER, innerHeight, BORDER, TILE);
        blitScaled(gui, right - BORDER, top + BORDER, TEXTURE_SIZE - BORDER, BORDER,
                BORDER, innerHeight, BORDER, TILE);
        // 四角
        blit(gui, left, top, 0, 0, BORDER, BORDER);
        blit(gui, right - BORDER, top, TEXTURE_SIZE - BORDER, 0, BORDER, BORDER);
        blit(gui, left, bottom - BORDER, 0, TEXTURE_SIZE - BORDER, BORDER, BORDER);
        blit(gui, right - BORDER, bottom - BORDER,
                TEXTURE_SIZE - BORDER, TEXTURE_SIZE - BORDER, BORDER, BORDER);
    }

    /** 画一个与紫金面板同风格的凹陷储物槽。 */
    public static void drawSlot(GuiGraphicsExtractor gui, int x, int y, boolean unlocked) {
        blit(gui, x, y, SLOT_U, SLOT_V, SLOT_SIZE, SLOT_SIZE);
        gui.fill(x + 1, y + 1, x + SLOT_SIZE - 1, y + SLOT_SIZE - 1, COLOR_SLOT_SHADE);
        gui.fill(x, y, x + SLOT_SIZE - 1, y + 1, COLOR_SLOT_DARK);
        gui.fill(x, y, x + 1, y + SLOT_SIZE - 1, COLOR_SLOT_DARK);
        gui.fill(x + 1, y + SLOT_SIZE - 1, x + SLOT_SIZE, y + SLOT_SIZE, COLOR_SLOT_LIGHT);
        gui.fill(x + SLOT_SIZE - 1, y + 1, x + SLOT_SIZE, y + SLOT_SIZE, COLOR_SLOT_LIGHT);
        if (!unlocked) {
            gui.fill(x, y, x + SLOT_SIZE, y + SLOT_SIZE, COLOR_LOCKED);
        }
    }

    /** 原尺寸取贴图上的一块区域。 */
    private static void blit(GuiGraphicsExtractor gui, int x, int y, int u, int v, int width, int height) {
        gui.blit(RenderPipelines.GUI_TEXTURED, PANEL_TEXTURE, x, y, u, v,
                width, height, TEXTURE_SIZE, TEXTURE_SIZE);
    }

    /** 把贴图上一块区域缩放到目标尺寸。 */
    private static void blitScaled(GuiGraphicsExtractor gui, int x, int y, int u, int v,
                                   int width, int height, int regionWidth, int regionHeight) {
        gui.blit(RenderPipelines.GUI_TEXTURED, PANEL_TEXTURE, x, y, u, v,
                width, height, regionWidth, regionHeight, TEXTURE_SIZE, TEXTURE_SIZE);
    }
}
