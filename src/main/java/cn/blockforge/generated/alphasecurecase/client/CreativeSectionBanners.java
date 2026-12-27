package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.CreativeSectionTabAccess;
import cn.blockforge.generated.alphasecurecase.ModCreativeTabs;
import cn.blockforge.generated.alphasecurecase.ModRegistry;
import cn.blockforge.generated.alphasecurecase.ScreenLayoutAccess;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/**
 * 创造模式物品栏「余烬携行」页签内的分组横幅。
 *
 * 页签内容里每个分段前面那块改名的灰玻璃板是分段标记，这里在页签内容刷新后把标记从
 * 物品列表里摘掉，换成占满一整行（9 格）的空行，并记下「第几行开始是哪个分段」；
 * 绘制时把这一整行画成带标题的横幅（贴图取 textures/gui/section_&lt;key&gt;.png）。
 * 空行里没有任何物品，所以鼠标悬停、拿取都不会碰到它，滚动条也照原版的算法自动算上新行数。
 */
public final class CreativeSectionBanners {
    /** 物品格在界面里的起点与格子尺寸，和原版 ItemPickerMenu 摆槽位的数字一致。 */
    private static final int GRID_X = 9;
    private static final int GRID_Y = 18;
    private static final int CELL = 18;
    private static final int COLUMNS = 9;
    private static final int VISIBLE_ROWS = 5;
    private static final int BANNER_WIDTH = COLUMNS * CELL;
    private static final int BANNER_HEIGHT = CELL;
    /** 横幅贴图就是 162x18，和原版界面同分辨率，缩放时保持像素风。 */
    private static final int TEXTURE_WIDTH = BANNER_WIDTH;
    private static final int TEXTURE_HEIGHT = BANNER_HEIGHT;
    private static final int TITLE_COLOR = 0xFFFFFFFF;
    /** 标题用原版字号（一格 8 像素高），不放大，和物品格里的小图标比例一致。 */
    private static final float TITLE_SCALE = 1.0F;
    /** 标题在横幅里的落点，和样图一致：槽位左起 4 像素、上 5 像素（8 像素字形上下居中）。 */
    private static final int TITLE_LEFT = 4;
    private static final int TITLE_TOP = 5;
    /** 标题背后的暗色衬底：左右各比文字宽 3 像素、高 14 像素、上下各留 2 像素。 */
    private static final int MASK_PAD_X = 3;
    private static final int MASK_TOP = 2;
    private static final int MASK_HEIGHT = 14;
    /** 贴图自带的边框（左/上深灰、右/下白）已经在贴图里，这里不用再补线。 */
    private static final int DEFAULT_MASK = 0xE0303238;

    /** 一个分段：标题（语言键翻译出来的文字）、横幅贴图和标题暗块的颜色。 */
    private record Section(String key, Component title, Identifier texture, int maskColor) {
    }

    private static final Map<String, Section> SECTIONS = createSections();

    /** 当前页签里每个横幅占第几行（0 起算，每行 9 格），按空行分好后的绝对行号。 */
    private static Map<Integer, Section> headerRows = Map.of();

    private CreativeSectionBanners() {
    }

    private static Map<String, Section> createSections() {
        Map<String, Section> map = new LinkedHashMap<>();
        for (String key : ModCreativeTabs.SECTION_KEYS) {
            map.put(key, new Section(key,
                    Component.translatable(ModCreativeTabs.sectionTitleKey(key)),
                    ModRegistry.id("textures/gui/section_" + key + ".png"),
                    maskColor(key)));
        }
        return map;
    }

    /**
     * 标题暗块的颜色，每个分段取自它那条街景左侧的平均色再压暗一半（见
     * tools/gen_section_banners.py 的输出），这样暗块和背后的画同一色系，和样图一样。
     */
    private static int maskColor(String key) {
        return switch (key) {
            case "cases" -> 0xE04B565D;
            case "backpacks" -> 0xE04F534E;
            case "chest_rigs" -> 0xE0533B26;
            case "misc" -> 0xE023233B;
            default -> DEFAULT_MASK;
        };
    }

    /** 离开本模组页签（或不在创造物品栏里）时清掉横幅状态。 */
    public static void clear() {
        headerRows = Map.of();
    }

    /**
     * 把页签物品列表里的分段标记换成占满一整行的横幅空行。
     *
     * @return 列表有没有被改动；改动了调用方要按原来的滚动比例重新铺一次槽位
     */
    public static boolean apply(CreativeModeInventoryScreen.ItemPickerMenu picker, CreativeModeTab tab) {
        if (!ModCreativeTabs.isMainTab(tab)) {
            clear();
            return false;
        }
        List<ItemStack> rebuilt = new ArrayList<>();
        Map<Integer, Section> rows = new LinkedHashMap<>();
        for (ItemStack stack : picker.items) {
            Section marker = sectionForMarker(stack);
            if (marker == null) {
                rebuilt.add(stack);
                continue;
            }
            // 横幅得占满一整行，前面不够一行的空位用空物品补齐
            while (rebuilt.size() % COLUMNS != 0) {
                rebuilt.add(ItemStack.EMPTY);
            }
            rows.put(rebuilt.size() / COLUMNS, marker);
            for (int i = 0; i < COLUMNS; i++) {
                rebuilt.add(ItemStack.EMPTY);
            }
        }
        if (rows.isEmpty()) {
            clear();
            return false;
        }
        picker.items.clear();
        picker.items.addAll(rebuilt);
        headerRows = rows;
        return true;
    }

    /** 分段标记是改名的灰玻璃板，名字等于某个分段的标题。 */
    private static Section sectionForMarker(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName == null) {
            return null;
        }
        String text = customName.getString();
        for (Section section : SECTIONS.values()) {
            if (text.equals(section.title().getString())) {
                return section;
            }
        }
        return null;
    }

    /**
     * 物品格和悬停高亮都画完之后调用：把当前可见的横幅行盖上去。
     * 此时界面的坐标平移已经弹回去了，所以这里传的是屏幕绝对坐标。
     */
    public static void draw(GuiGraphicsExtractor gui, AbstractContainerScreen<?> screen) {
        if (headerRows.isEmpty() || !(screen instanceof CreativeModeInventoryScreen)) {
            return;
        }
        if (!(screen instanceof CreativeSectionTabAccess access) || !access.alphaSecureCase$isMainTab()) {
            return;
        }
        if (!(screen.getMenu() instanceof CreativeModeInventoryScreen.ItemPickerMenu picker)) {
            return;
        }
        if (!(screen instanceof ScreenLayoutAccess layout)) {
            return;
        }
        int left = layout.alphaSecureCase$leftPos() + GRID_X;
        int top = layout.alphaSecureCase$topPos() + GRID_Y;
        int topRow = topRow(picker.items.size(), access.alphaSecureCase$scrollOffs());
        Font font = Minecraft.getInstance().font;
        for (Map.Entry<Integer, Section> entry : headerRows.entrySet()) {
            int row = entry.getKey();
            if (row < topRow || row >= topRow + VISIBLE_ROWS) {
                continue;
            }
            drawBanner(gui, font, entry.getValue(), left, top + (row - topRow) * CELL);
        }
    }

    /** 和原版 ItemPickerMenu.getRowIndexForScroll 同样的算法，算出当前最上面是第几行。 */
    private static int topRow(int itemCount, float scrollOffs) {
        int scrollableRows = Mth.positiveCeilDiv(itemCount, COLUMNS) - VISIBLE_ROWS;
        return Math.max(0, (int) ((double) (scrollOffs * (float) scrollableRows) + 0.5));
    }

    private static void drawBanner(GuiGraphicsExtractor gui, Font font, Section section, int x, int y) {
        gui.blit(RenderPipelines.GUI_TEXTURED, section.texture(), x, y, 0.0F, 0.0F,
                BANNER_WIDTH, BANNER_HEIGHT,
                TEXTURE_WIDTH, TEXTURE_HEIGHT, TEXTURE_WIDTH, TEXTURE_HEIGHT);
        // 标题暗块：宽按文字长度走，和样图一样左对齐在横幅左端、上下各留 2 像素
        int textWidth = font.width(section.title());
        int maskX = x + TITLE_LEFT - MASK_PAD_X;
        int maskY = y + MASK_TOP;
        gui.fill(maskX, maskY, maskX + textWidth + MASK_PAD_X * 2,
                maskY + MASK_HEIGHT, section.maskColor());
        // 标题：原版字号、白色带投影，压在暗块上
        gui.pose().pushMatrix();
        gui.pose().translate(x + TITLE_LEFT, y + TITLE_TOP);
        if (TITLE_SCALE != 1.0F) {
            gui.pose().scale(TITLE_SCALE, TITLE_SCALE);
        }
        gui.text(font, section.title(), 0, 0, TITLE_COLOR, true);
        gui.pose().popMatrix();
    }
}
