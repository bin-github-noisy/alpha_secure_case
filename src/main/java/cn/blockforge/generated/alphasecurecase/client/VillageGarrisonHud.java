package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.ModRegistry;
import cn.blockforge.generated.alphasecurecase.UnMissionBadgeItem;
import cn.blockforge.generated.alphasecurecase.UnVillageGarrison;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;

/**
 * 【联合国部队驻扎中】进度条：只显示戴着 UN 特派团身份牌、并且正在村里（进攻中或已驻防）的玩家。
 *
 * <p>进攻中：进度 = 已击退的拾荒者 / 总数，副标题写还剩几只；
 * 驻防完成后：进度条满格、标题换成【UN 驻防村庄】、副标题写村里常驻的 UN 士兵数。
 * 服务端每 20 刻推一次快照，超过 3 秒没收到就当没了（防止网络卡住时残留一条假进度条）。</p>
 */
public final class VillageGarrisonHud {
    private static final int BAR_WIDTH = 168;
    private static final int BAR_HEIGHT = 8;
    private static final int PANEL = 0xDA151813;
    private static final int BAR_BACK = 0xFF2A2E2A;
    private static final int BAR_BORDER = 0xFF797357;
    private static final int SIEGE_TITLE = 0xFFF0DBA4;
    private static final int SIEGE_FILL = 0xFFE0A33A;
    private static final int GARRISON_TITLE = 0xFF8FD7FF;
    private static final int GARRISON_FILL = 0xFF5FC8E8;
    private static final int SUBTITLE = 0xFFBFBFBF;
    /** 快照多久没更新就算过期（纳秒）。 */
    private static final long STALE_NANOS = 3_000_000_000L;

    private static UnVillageGarrison.Status snapshot;
    private static LocalPlayer snapshotOwner;
    private static long snapshotTime;

    private VillageGarrisonHud() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(UnVillageGarrison.Status.TYPE, (payload, context) -> {
            snapshot = payload;
            snapshotOwner = context.player();
            snapshotTime = System.nanoTime();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, ModRegistry.id("un_garrison"),
                (gui, delta) -> draw(gui));
    }

    private static void clear() {
        snapshot = null;
        snapshotOwner = null;
    }

    private static void draw(GuiGraphicsExtractor gui) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer wearer = client.player;
        if (wearer == null || !UnMissionBadgeItem.isWorn(wearer)) {
            clear();
            return;
        }
        if (client.gui.screen() != null || snapshot == null || snapshotOwner != wearer
                || snapshot.state() == UnVillageGarrison.STATE_NONE
                || System.nanoTime() - snapshotTime > STALE_NANOS) {
            return;
        }
        boolean siege = snapshot.state() == UnVillageGarrison.STATE_SIEGE;
        int centerX = gui.guiWidth() / 2;
        int top = 18;
        int left = centerX - BAR_WIDTH / 2;
        gui.fill(left - 6, top - 4, left + BAR_WIDTH + 6, top + 36, PANEL);
        gui.centeredText(client.font, Component.translatable(siege
                        ? "hud.alpha_secure_case.un_garrison_siege"
                        : "hud.alpha_secure_case.un_garrison_garrison"),
                centerX, top, siege ? SIEGE_TITLE : GARRISON_TITLE);
        gui.fill(left, top + 12, left + BAR_WIDTH, top + 12 + BAR_HEIGHT, BAR_BACK);
        int filled = Math.round(BAR_WIDTH * Math.clamp(snapshot.progress(), 0.0F, 1.0F));
        if (filled > 0) {
            gui.fill(left, top + 12, left + filled, top + 12 + BAR_HEIGHT,
                    siege ? SIEGE_FILL : GARRISON_FILL);
        }
        gui.outline(left - 1, top + 11, left + BAR_WIDTH + 1, top + 12 + BAR_HEIGHT + 1, BAR_BORDER);
        gui.centeredText(client.font, Component.translatable(siege
                ? "hud.alpha_secure_case.un_garrison_remaining"
                : "hud.alpha_secure_case.un_garrison_soldiers",
                siege ? snapshot.scavengers() : snapshot.soldiers(),
                siege ? snapshot.total() : UnVillageGarrison.GARRISON_MAX),
                centerX, top + 23, SUBTITLE);
    }
}
