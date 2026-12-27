package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家身上的背包槽数据：BACKPACK 保存装在背包槽里的背包物品（连同包内物品）。
 * 跟安全箱的 SECURE_CASE 不同，这里故意不设置 copyOnDeath：
 * 背包不是安全箱，死亡时会照常掉落（ModEvents 里在死亡时把它丢到地上），
 * 只有 keepInventory 规则打开时才跟着保留。
 */
public final class PlayerBackpackData {
    public static final AttachmentType<ItemStack> BACKPACK = AttachmentRegistry.<ItemStack>builder()
            .initializer(() -> ItemStack.EMPTY)
            // 背包体积超标同样会让客户端一进世界就掉线，读档时就先清理好
            .persistent(ItemNbtGuard.sanitizeOnDecode(ItemStack.OPTIONAL_CODEC))
            // 同步给附近所有玩家，这样别人的客户端也能看到背在背后的背包
            .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
            .buildAndRegister(ModRegistry.id("backpack"));

    private PlayerBackpackData() {
    }

    public static void init() {
    }

    public static ItemStack getBackpack(Player player) {
        ItemStack stack = player.getAttachedOrElse(BACKPACK, ItemStack.EMPTY);
        if (stack != ItemStack.EMPTY && stack.isEmpty()) {
            player.setAttached(BACKPACK, ItemStack.EMPTY);
            stack = ItemStack.EMPTY;
        }
        return stack;
    }

    public static void setBackpack(Player player, ItemStack stack) {
        player.setAttached(BACKPACK, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    public static boolean isInstalled(Player player) {
        return getBackpack(player).getItem() instanceof BackpackItem;
    }
}
