package cn.blockforge.generated.alphasecurecase.client;

import cn.blockforge.generated.alphasecurecase.BackpackMenu;
import cn.blockforge.generated.alphasecurecase.ChestRigArmor;
import cn.blockforge.generated.alphasecurecase.ChestRigItem;
import cn.blockforge.generated.alphasecurecase.ChestRigMenu;
import cn.blockforge.generated.alphasecurecase.ChestRigWheel;
import cn.blockforge.generated.alphasecurecase.GeneratedMod;
import cn.blockforge.generated.alphasecurecase.ModNetworking;
import cn.blockforge.generated.alphasecurecase.ModRegistry;
import cn.blockforge.generated.alphasecurecase.PouchMenu;
import cn.blockforge.generated.alphasecurecase.ScavengerRegistry;
import cn.blockforge.generated.alphasecurecase.UnSoldierRegistry;
import cn.blockforge.generated.alphasecurecase.SecureCaseScreenMenu;
import cn.blockforge.generated.alphasecurecase.SecureCaseWeight;
import cn.blockforge.generated.alphasecurecase.StallWatchdog;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.UnbakedModelDeserializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class AlphaSecureCaseClient implements ClientModInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger(GeneratedMod.MOD_ID);
    /** 按下按键后等多少 tick（约 3 秒）仍没看到界面就把这次请求记进日志。 */
    private static final int OPEN_SCREEN_TIMEOUT_TICKS = 60;

    /** 客户端线程卡住时由它把调用栈写进日志（正常游玩不输出任何东西）。 */
    private static final StallWatchdog CLIENT_WATCHDOG = new StallWatchdog("客户端", "Render thread");

    private static KeyMapping openCaseKey;
    private static KeyMapping openBackpackKey;
    private static KeyMapping openChestRigKey;
    private static KeyMapping openWheelKey;
    private static String pendingOpenName;
    private static int pendingOpenTicks;

    @Override
    public void onInitializeClient() {
        UnbakedModelDeserializer.register(ModRegistry.id("mesh"),
                (json, context) -> MeshUnbakedModel.fromJson(json));
        // 模型加载完时记下每个网格模型对应的模型 id，拾荒者渲染时按物品找它们的低模
        ModelLoadingPlugin.register(plugin -> plugin.modifyModelOnLoad().register((model, context) -> {
            if (model instanceof MeshUnbakedModel mesh) {
                MeshUnbakedModel.registerMesh(context.id(), mesh);
            }
            return model;
        }));
        MenuScreens.register(SecureCaseScreenMenu.menuType(), SecureCaseScreen::new);
        MenuScreens.register(PouchMenu.menuType(), PouchScreen::new);
        MenuScreens.register(BackpackMenu.menuType(), BackpackScreen::new);
        MenuScreens.register(ChestRigMenu.menuType(), ChestRigScreen::new);
        CommRadarHud.init();
        VillageGarrisonHud.init();
        EntityRendererRegistry.register(ScavengerRegistry.SCAVENGER, ScavengerRenderer::new);
        EntityRendererRegistry.register(UnSoldierRegistry.UN_SOLDIER, UnSoldierRenderer::new);
        // 给玩家渲染器挂一个层：把背包槽里的背包画在角色背后
        LivingEntityRenderLayerRegistrationCallback.EVENT.register((entityType, renderer, helper, context) -> {
            if (renderer instanceof AvatarRenderer<?> avatarRenderer) {
                helper.register(new ChestRigRenderLayer(avatarRenderer));
                helper.register(new BackpackRenderLayer(avatarRenderer));
                helper.register(new UnHelmetRenderLayer(avatarRenderer));
                helper.register(new UnBadgeRenderLayer(avatarRenderer));
            }
        });
        // 所有携行装备按键共用同一个分类。
        KeyMapping.Category category = KeyMapping.Category.register(ModRegistry.id("main"));
        openCaseKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.alpha_secure_case.open_case", InputConstants.Type.KEYBOARD, InputConstants.KEY_B,
                category));
        openBackpackKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.alpha_secure_case.open_backpack", InputConstants.Type.KEYBOARD, InputConstants.KEY_N,
                category));
        openChestRigKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.alpha_secure_case.open_chest_rig", InputConstants.Type.KEYBOARD, InputConstants.KEY_V,
                category));
        openWheelKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.alpha_secure_case.open_wheel", InputConstants.Type.KEYBOARD, InputConstants.KEY_C,
                category));
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> CLIENT_WATCHDOG.start());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> CLIENT_WATCHDOG.stop());
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            CLIENT_WATCHDOG.heartbeat();
            // 客户端同步本地玩家的负重修速，避免联机/单机本地预测与服务端不一致。
            // 单独包一层 try/catch：这里的异常绝不能把后面的按键处理一起带崩
            if (client.player != null) {
                try {
                    SecureCaseWeight.apply(client.player);
                } catch (Throwable error) {
                    LOGGER.error("Failed to apply secure case weight on client", error);
                }
                try {
                    ChestRigArmor.apply(client.player);
                } catch (Throwable error) {
                    LOGGER.error("Failed to apply chest rig armor on client", error);
                }
            }
            // 按下按键后等一会儿看界面有没有真的弹出来，没弹出来就在日志里留个记号
            if (pendingOpenName != null) {
                if (client.gui.screen() != null) {
                    pendingOpenName = null;
                } else if (--pendingOpenTicks <= 0) {
                    LOGGER.warn("Pressed the {} key but no container screen appeared, the open request never took effect",
                            pendingOpenName);
                    pendingOpenName = null;
                }
            }
            while (openCaseKey.consumeClick()) {
                // 只在游戏里且没有打开其他界面时响应，避免和背包/聊天里的 B 冲突
                if (client.player == null || client.gui.screen() != null) {
                    continue;
                }
                LOGGER.info("Key B pressed: requesting the secure case screen");
                ClientPlayNetworking.send(ModNetworking.OpenSecureCasePayload.INSTANCE);
                armOpenWatchdog("secure case");
            }
            while (openBackpackKey.consumeClick()) {
                // 同理，只在没有打开其他界面时响应 N 键
                if (client.player == null || client.gui.screen() != null) {
                    continue;
                }
                LOGGER.info("Key N pressed: requesting the backpack screen");
                ClientPlayNetworking.send(ModNetworking.OpenBackpackPayload.INSTANCE);
                armOpenWatchdog("backpack");
            }
            while (openChestRigKey.consumeClick()) {
                if (client.player == null || client.gui.screen() != null) {
                    continue;
                }
                LOGGER.info("Key V pressed: requesting the chest rig screen");
                ClientPlayNetworking.send(ModNetworking.OpenChestRigPayload.INSTANCE);
                armOpenWatchdog("chest rig");
            }
            while (openWheelKey.consumeClick()) {
                // 短按可能在同一个 tick 内就已松开，此时不要再弹出没有松键事件的界面。
                if (!openWheelKey.isDown() || client.player == null || client.gui.screen() != null
                        || !client.player.isAlive() || client.player.isSpectator() || client.player.isUsingItem()) {
                    continue;
                }
                openChestRigWheel(client);
            }
        });
    }

    /** 空胸挂也能打开轮盘收纳主手物品。 */
    private static void openChestRigWheel(net.minecraft.client.Minecraft client) {
        ItemStack rig = client.player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(rig.getItem() instanceof ChestRigItem)) {
            client.player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_no_rig"));
            return;
        }
        List<ChestRigWheel.Entry> entries = ChestRigWheel.entriesOf(rig, client.player.getMainHandItem());
        if (entries.isEmpty()) {
            client.player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.rig_wheel_empty"));
            return;
        }
        client.gui.setScreen(new ItemWheelScreen(entries));
    }

    /** 轮盘界面用它判断“松开的是不是打开轮盘的那个键”，改了键位也跟着走。 */
    public static boolean wheelKeyMatches(KeyEvent event) {
        return openWheelKey != null && openWheelKey.matches(event);
    }

    public static boolean wheelKeyMatches(MouseButtonEvent event) {
        return openWheelKey != null && openWheelKey.matchesMouse(event);
    }

    /** 轮盘提示语里显示的当前按键名，玩家改了键位提示也跟着变。 */
    public static Component wheelKeyName() {
        return openWheelKey == null ? Component.literal("C") : openWheelKey.getTranslatedKeyMessage();
    }

    /** 记下这次按键对应的界面名，等下个 tick 起检查界面有没有出现。 */
    private static void armOpenWatchdog(String name) {
        pendingOpenName = name;
        pendingOpenTicks = OPEN_SCREEN_TIMEOUT_TICKS;
    }
}
