package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.CommRadar;
import cn.blockforge.generated.alphasecurecase.ModRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;

/** 北朝上的区块雷达；只使用服务端发给佩戴者的快照。 */
public final class CommRadarHud {
    private static final int CELL = 13;
    private static final int DIAMETER = 2 * CommRadar.CHUNK_RADIUS + 1;
    private static final int MAP_SIZE = CELL * DIAMETER;
    private static final int PLAYER_COLOR = 0xFF73CFFF;
    private static final int HOSTILE_COLOR = 0xFFFF7073;
    private static final int BORDER = 0xFF797357;

    private static CommRadar.Snapshot snapshot;
    private static LocalPlayer snapshotOwner;
    private static long snapshotTime;

    private CommRadarHud() {
    }

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(CommRadar.Snapshot.TYPE, (payload, context) -> {
            snapshot = payload;
            snapshotOwner = context.player();
            snapshotTime = System.nanoTime();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clear());
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR, ModRegistry.id("comm_radar"),
                (gui, delta) -> draw(gui));
    }

    private static void clear() {
        snapshot = null;
        snapshotOwner = null;
    }

    private static void draw(GuiGraphicsExtractor gui) {
        Minecraft client = Minecraft.getInstance();
        LocalPlayer wearer = client.player;
        if (wearer == null || !CommRadar.isEquipped(wearer)) {
            clear();
            return;
        }
        if (client.gui.screen() != null || snapshot == null || snapshotOwner != wearer
                || !snapshot.dimension().equals(wearer.level().dimension())
                || System.nanoTime() - snapshotTime > 1_000_000_000L) {
            return;
        }

        int x = 10;
        int y = 22;
        gui.fill(x - 3, y - 13, x + MAP_SIZE + 4, y + MAP_SIZE + 26, 0xDA151813);
        gui.text(client.font, "COMM 3 BVS", x, y - 11, 0xFFF0DBA4, false);
        gui.text(client.font, "N", x + MAP_SIZE - 7, y - 11, 0xFFF0DBA4, false);
        for (int i = 0; i <= DIAMETER; i++) {
            int color = i == 0 || i == DIAMETER ? BORDER : 0xFF343D34;
            int step = i * CELL;
            gui.fill(x + step, y, x + step + 1, y + MAP_SIZE + 1, color);
            gui.fill(x, y + step, x + MAP_SIZE + 1, y + step + 1, color);
        }
        ChunkPos center = wearer.chunkPosition();
        int startX = (center.x() - CommRadar.CHUNK_RADIUS) * 16;
        int startZ = (center.z() - CommRadar.CHUNK_RADIUS) * 16;
        for (CommRadar.Contact contact : snapshot.contacts()) {
            int dx = contact.pos().getX() - startX;
            int dz = contact.pos().getZ() - startZ;
            if (dx >= 0 && dx < DIAMETER * 16 && dz >= 0 && dz < DIAMETER * 16) {
                dot(gui, x + offset(dx + 0.5), y + offset(dz + 0.5),
                        contact.player() ? PLAYER_COLOR : HOSTILE_COLOR);
            }
        }
        dot(gui, x + offset(wearer.getX() - startX), y + offset(wearer.getZ() - startZ), 0xFFF9F1D7);
        gui.text(client.font, Component.translatable("hud.alpha_secure_case.comm_players", snapshot.players()),
                x, y + MAP_SIZE + 4, PLAYER_COLOR, false);
        gui.text(client.font, Component.translatable("hud.alpha_secure_case.comm_hostiles", snapshot.hostiles()),
                x, y + MAP_SIZE + 14, HOSTILE_COLOR, false);
    }

    private static int offset(double blocks) {
        return Math.clamp((int) (blocks * CELL / 16), 1, MAP_SIZE - 2);
    }

    private static void dot(GuiGraphicsExtractor gui, int x, int y, int color) {
        gui.fill(x - 1, y - 1, x + 2, y + 2, color);
    }
}
