package cn.blockforge.generated.alphasecurecase;

import java.util.List;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** 按 N 键时由服务端创建并打开的背包界面，标题和格子尺寸取自目标背包；套包时标题会标出第几层。 */
public final class BackpackMenuProvider implements ExtendedMenuProvider<BackpackMenu.BackpackData> {
    private final Component title;
    private final BackpackMenu.BackpackData data;

    public BackpackMenuProvider(ItemStack backpackStack, List<Integer> path) {
        int layer = path.size() + 1;
        this.title = layer > 1
                ? Component.translatable("gui.alpha_secure_case.backpack_layer",
                        backpackStack.getHoverName(), layer, BackpackItem.MAX_NESTING_DEPTH)
                : backpackStack.getHoverName();
        if (backpackStack.getItem() instanceof BackpackItem backpack) {
            this.data = new BackpackMenu.BackpackData(backpack.compartments(), path);
        } else {
            this.data = new BackpackMenu.BackpackData(
                    BackpackItem.SATCHEL_COLUMNS, BackpackItem.SATCHEL_ROWS, path);
        }
    }

    @Override
    public Component getDisplayName() {
        return this.title;
    }

    @Override
    public BackpackMenu.BackpackData getScreenOpeningData(ServerPlayer player) {
        return this.data;
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new BackpackMenu(syncId, inventory, this.data);
    }
}
