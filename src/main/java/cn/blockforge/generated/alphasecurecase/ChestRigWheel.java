package cn.blockforge.generated.alphasecurecase;

import com.mojang.datafixers.util.Pair;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.HashOps;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;

/** 所有 ChestRigItem（包括附加包注册的胸挂）共用的快捷使用逻辑。 */
public final class ChestRigWheel {
    // 仅用于轮盘请求，不是容器格号。收纳时校验的是主手快照，空位由服务端选取。
    private static final int STOW = -1;
    private static final Identifier TACZ_GUN = Identifier.fromNamespaceAndPath("tacz", "modern_kinetic_gun");
    private static final Class<?> TACZ_GUN_API = findGunInterface();

    private ChestRigWheel() {
    }

    // 枪包通常共用同一个物品 ID；另兼容实现 IGun 的扩展物品，不强制依赖 TaCZ。
    private static Class<?> findGunInterface() {
        try {
            return Class.forName("com.tacz.guns.api.item.IGun", false, ChestRigWheel.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError unavailable) {
            return null;
        }
    }

    public static boolean isTaczGun(ItemStack stack) {
        return TACZ_GUN.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))
                || (TACZ_GUN_API != null && TACZ_GUN_API.isInstance(stack.getItem()));
    }

    public record Entry(int slot, ItemStack stack) {
        public boolean isStow() {
            return slot == STOW;
        }
    }

    /** 保留真实格号，跳过插板，所有空储物格合并成一个收纳入口。 */
    public static List<Entry> entriesOf(ItemStack rig, ItemStack main) {
        if (!(rig.getItem() instanceof ChestRigItem)) {
            return List.of();
        }
        NonNullList<ItemStack> slots = ChestRigItem.slotsOf(rig);
        List<Entry> entries = new ArrayList<>();
        for (int slot = ChestRigItem.STORAGE_START; slot < slots.size(); slot++) {
            ItemStack stack = slots.get(slot);
            if (!stack.isEmpty()) {
                entries.add(new Entry(slot, stack));
            }
        }
        if (!main.isEmpty() && entries.size() < slots.size() - ChestRigItem.STORAGE_START) {
            entries.add(new Entry(STOW, main.copy()));
        }
        return List.copyOf(entries);
    }

    /** 轮盘提示与服务端共用判定；不先调用 use，避免误射、消耗或触发冷却。 */
    public static boolean requiresHold(ItemStack stack, Player player) {
        return stack.getUseDuration(player) > 0 || stack.useOnRelease();
    }

    private static boolean swapToMainHand(ServerPlayer player, ChestRigStorage storage, int slot, ItemStack choice) {
        ItemStack main = player.getMainHandItem();
        ItemStack replacement = main.copyWithCount(Math.min(main.getCount(), ChestRigSlot.STACK_LIMIT));
        if (!main.isEmpty() && !storage.canPlaceItem(slot, replacement)) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_swap_blocked", main.getHoverName()));
            return false;
        }

        // 胸挂每格一件。先为主手多出的物品安排去处，确认全部放得下再改动任何槽位。
        var inventory = player.getInventory();
        int left = main.getCount() - replacement.getCount();
        Map<Integer, ItemStack> changes = new HashMap<>();
        for (int i = 0; left > 0 && i < inventory.getNonEquipmentItems().size(); i++) {
            ItemStack other = inventory.getItem(i);
            if (i == inventory.getSelectedSlot() || !ItemStack.isSameItemSameComponents(main, other)) {
                continue;
            }
            int amount = Math.min(left, other.getMaxStackSize() - other.getCount());
            if (amount > 0) {
                changes.put(i, other.copyWithCount(other.getCount() + amount));
                left -= amount;
            }
        }
        if (left > 0) {
            int freeSlot = inventory.getFreeSlot();
            if (freeSlot < 0 || left > main.getMaxStackSize()) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_swap_full"));
                return false;
            }
            changes.put(freeSlot, main.copyWithCount(left));
        }

        storage.setItem(slot, replacement);
        player.setItemInHand(InteractionHand.MAIN_HAND, choice);
        changes.forEach(inventory::setItem);
        inventory.setChanged();
        InstalledItemSync.pushToClient(player);
        return true;
    }

    private static boolean stowMainHand(ServerPlayer player, ChestRigStorage storage, ItemStack main) {
        ItemStack stored = main.copyWithCount(Math.min(main.getCount(), ChestRigSlot.STACK_LIMIT));
        for (int slot = ChestRigItem.STORAGE_START; slot < storage.getContainerSize(); slot++) {
            if (!storage.getItem(slot).isEmpty()) {
                continue;
            }
            if (!storage.canPlaceItem(slot, stored)) {
                player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_stow_blocked", main.getHoverName()));
                return false;
            }
            storage.setItem(slot, stored);
            player.setItemInHand(InteractionHand.MAIN_HAND, main.copyWithCount(main.getCount() - stored.getCount()));
            player.getInventory().setChanged();
            InstalledItemSync.pushToClient(player);
            return true;
        }
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_stow_full"));
        return false;
    }

    /** 请求只描述选择，不接受客户端提供的物品栈。 */
    public static boolean useSlot(ServerPlayer player, int slot, HashedStack expected) {
        if (!player.isAlive() || player.isSpectator() || player.isUsingItem() || player.isSleeping()
                || player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) {
            return false;
        }
        ItemStack rig = player.getItemBySlot(EquipmentSlot.CHEST);
        if (!(rig.getItem() instanceof ChestRigItem item)
                || (slot != STOW && (slot < ChestRigItem.STORAGE_START || slot >= item.totalSlots()))) {
            return false;
        }
        ChestRigStorage storage = new ChestRigStorage(player, item.totalSlots());
        ItemStack stack = slot == STOW ? player.getMainHandItem() : storage.getItem(slot);
        // 沿用原版容器点击的物品快照，避免同数量、不同效果的药水在传输期间被调换后误用。
        var ops = player.registryAccess().createSerializationContext(HashOps.CRC32C_INSTANCE);
        if (stack.isEmpty() || !expected.matches(stack, component -> component.encodeValue(ops).getOrThrow().asInt())) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_changed"));
            return false;
        }
        Component name = stack.getHoverName();
        if (!stack.isItemEnabled(player.level().enabledFeatures())) {
            return cannotUse(player, name);
        }
        if (slot == STOW) {
            return stowMainHand(player, storage, stack);
        }
        // 枪械只换手，绝不尝试调用 use；保留整把枪的弹药、配件等组件。
        if (isTaczGun(stack) || requiresHold(stack, player)) {
            return swapToMainHand(player, storage, slot, stack);
        }
        Equippable equipment = stack.get(DataComponents.EQUIPPABLE);
        if (equipment != null && equipment.slot() == EquipmentSlot.CHEST) {
            player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_chest_blocked"));
            return false;
        }
        if (player.getCooldowns().isOnCooldown(stack)) {
            return cannotUse(player, name);
        }

        // 只有即时使用物品才临时换手。先取出再使用，物品回调期间胸挂内没有第二份。
        ItemStack main = player.getMainHandItem();
        ItemStack working = storage.removeItemNoUpdate(slot);
        player.setItemInHand(InteractionHand.MAIN_HAND, working);
        try {
            // 只调用物品的右键逻辑，避免 gameMode.useItem 在临时换手时广播整个背包。
            InteractionResult result = working.use(player.level(), player, InteractionHand.MAIN_HAND);
            if (!result.consumesAction() || player.isUsingItem()) {
                return cannotUse(player, name);
            }
            if (result instanceof InteractionResult.Success success && success.heldItemTransformedTo() != null) {
                player.setItemInHand(InteractionHand.MAIN_HAND, success.heldItemTransformedTo());
            }
            return true;
        } finally {
            boolean started = player.isUsingItem();
            if (started) {
                player.stopUsingItem();
            }
            ItemStack remainder = player.getMainHandItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            if (started) {
                // startUsingItem 会立即广播临时主手；同一 tick 恢复原物品不会触发装备差分。
                player.level().getChunkSource().sendToTrackingPlayers(player,
                        new ClientboundSetEquipmentPacket(player.getId(), List.of(Pair.of(EquipmentSlot.MAINHAND, main.copy()))));
            }
            if (!remainder.isEmpty()) {
                // 回调可能改过装备或插板；只动仍为空的原格，不能覆盖新物品或绕过嵌套限制。
                if (storage.rigStack().getItem() == item && storage.getItem(slot).isEmpty()
                        && storage.canPlaceItem(slot, remainder)) {
                    storage.setItem(slot, remainder);
                } else {
                    player.getInventory().placeItemBackInInventory(remainder, Prediction.SERVER_ONLY);
                }
            }
            InstalledItemSync.pushToClient(player);
        }
    }

    private static boolean cannotUse(ServerPlayer player, Component name) {
        player.sendOverlayMessage(Component.translatable("message.alpha_secure_case.wheel_cannot_use", name));
        return false;
    }
}
