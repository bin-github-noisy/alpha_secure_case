package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** 按 V 键时由服务端创建并打开的防弹胸挂界面。 */
public final class ChestRigMenuProvider implements ExtendedMenuProvider<ChestRigMenu.RigData> {
    private final Component title;
    private final ChestRigMenu.RigData data;

    public ChestRigMenuProvider(Component title, List<ChestRigItem.Compartment> compartments) {
        this.title = title;
        this.data = new ChestRigMenu.RigData(compartments);
    }

    @Override
    public Component getDisplayName() {
        return this.title;
    }

    @Override
    public ChestRigMenu.RigData getScreenOpeningData(ServerPlayer player) {
        return this.data;
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new ChestRigMenu(syncId, inventory, this.data);
    }
}
