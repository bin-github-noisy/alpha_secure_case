package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** 右键打开针剂包时由服务端创建并打开的界面。 */
public final class PouchMenuProvider implements ExtendedMenuProvider<PouchMenu.PouchData> {
    private final int inventorySlot;
    private final Component title;

    public PouchMenuProvider(int inventorySlot, Component title) {
        this.inventorySlot = inventorySlot;
        this.title = title;
    }

    @Override
    public Component getDisplayName() {
        return this.title;
    }

    @Override
    public PouchMenu.PouchData getScreenOpeningData(ServerPlayer player) {
        return new PouchMenu.PouchData(this.inventorySlot);
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new PouchMenu(syncId, inventory, new PouchMenu.PouchData(this.inventorySlot));
    }
}
