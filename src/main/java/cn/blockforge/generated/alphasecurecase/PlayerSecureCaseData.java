package cn.blockforge.generated.alphasecurecase;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家身上的安全箱数据：SECURE_CASE 保存已经安装进槽位的安全箱物品（连同箱内物品），
 * FIRST_JOIN_GRANTED 记录是否已经发过首次进入存档的初始安全箱。
 * 两者都不随玩家背包掉落，所以死亡后箱子与箱内物品都会保留。
 */
public final class PlayerSecureCaseData {
    public static final AttachmentType<ItemStack> SECURE_CASE = AttachmentRegistry.<ItemStack>builder()
            .initializer(() -> ItemStack.EMPTY)
            // 存档里读出来的安全箱先清一遍体积，别等同步给客户端时才超 2MB 掉线
            .persistent(ItemNbtGuard.sanitizeOnDecode(ItemStack.OPTIONAL_CODEC))
            .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.targetOnly())
            .copyOnDeath()
            .buildAndRegister(ModRegistry.id("secure_case"));

    public static final AttachmentType<Boolean> FIRST_JOIN_GRANTED = AttachmentRegistry.<Boolean>builder()
            .initializer(() -> Boolean.FALSE)
            .persistent(Codec.BOOL)
            .copyOnDeath()
            .buildAndRegister(ModRegistry.id("first_join_granted"));

    private PlayerSecureCaseData() {
    }

    public static void init() {
    }

    public static ItemStack getCase(Player player) {
        ItemStack stack = player.getAttachedOrElse(SECURE_CASE, ItemStack.EMPTY);
        if (stack != ItemStack.EMPTY && stack.isEmpty()) {
            player.setAttached(SECURE_CASE, ItemStack.EMPTY);
            stack = ItemStack.EMPTY;
        }
        return stack;
    }

    public static void setCase(Player player, ItemStack stack) {
        player.setAttached(SECURE_CASE, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    public static SecureCaseDefinition getInstalledDefinition(Player player) {
        ItemStack stack = getCase(player);
        return stack.getItem() instanceof SecureCaseItem item ? item.definition() : null;
    }

    public static boolean isInstalled(Player player) {
        return getCase(player).getItem() instanceof SecureCaseItem;
    }
}
