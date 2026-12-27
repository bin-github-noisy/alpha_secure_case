package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** 安全箱槽位背后的容器：直接读写玩家身上的安全箱物品。 */
public final class SecureCaseContainer implements Container {
    private final Player player;

    public SecureCaseContainer(Player player) {
        this.player = player;
    }

    /** 只有服务端才是数据的唯一写入方，客户端一律只读。 */
    public boolean isServerSide() {
        return !this.player.level().isClientSide();
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return PlayerSecureCaseData.getCase(player).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return PlayerSecureCaseData.getCase(player);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = PlayerSecureCaseData.getCase(player);
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack removed = stack.split(amount);
        if (stack.isEmpty()) {
            PlayerSecureCaseData.setCase(player, ItemStack.EMPTY);
        }
        setChanged();
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = PlayerSecureCaseData.getCase(player);
        PlayerSecureCaseData.setCase(player, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        PlayerSecureCaseData.setCase(player, stack);
        setChanged();
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public void clearContent() {
        PlayerSecureCaseData.setCase(player, ItemStack.EMPTY);
    }
}
