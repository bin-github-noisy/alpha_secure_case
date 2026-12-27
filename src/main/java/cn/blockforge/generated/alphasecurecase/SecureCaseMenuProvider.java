package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/** 按 B 键时由服务端创建并打开的安全箱界面。 */
public final class SecureCaseMenuProvider implements ExtendedMenuProvider<SecureCaseScreenMenu.ScreenData> {
    private final SecureCaseDefinition definition;
    private final Component title;

    public SecureCaseMenuProvider(SecureCaseDefinition definition) {
        this.definition = definition;
        this.title = new ItemStack(definition.item()).getHoverName();
    }

    @Override
    public Component getDisplayName() {
        return this.title;
    }

    @Override
    public SecureCaseScreenMenu.ScreenData getScreenOpeningData(ServerPlayer player) {
        return screenData(this.definition);
    }

    @Override
    public AbstractContainerMenu createMenu(int syncId, Inventory inventory, Player player) {
        return new SecureCaseScreenMenu(syncId, inventory, screenData(this.definition));
    }

    private static SecureCaseScreenMenu.ScreenData screenData(SecureCaseDefinition definition) {
        return new SecureCaseScreenMenu.ScreenData(definition.width(), definition.height(),
                definition.extraWidth(), definition.extraHeight());
    }
}
