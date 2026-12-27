package cn.blockforge.generated.alphasecurecase;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 玩家脖子上的 UN 特派团身份牌：BADGE 保存戴在身上的那块身份牌（连同物品本身的组件）。
 *
 * <p>身份牌不占装备槽，也不需要从物品栏拖到某个格子里：拿着它右键就戴到脖子上，
 * 戴好后原物品从手上消失、改存在这份 attachment 里；潜行 + 空手右键就摘下来放回背包。
 * 因为同步给了所有客户端（{@link AttachmentSyncPredicate#all()}），
 * 别的玩家也能在你的胸前看到这块牌子（渲染见 {@code UnBadgeRenderLayer}）。</p>
 *
 * <p>死亡后跟着复活（{@code copyOnDeath}）：身份牌是身份凭证，不是会被爆掉的装备，
 * 戴上它就该一直算数。</p>
 */
public final class PlayerBadgeData {
    public static final AttachmentType<ItemStack> BADGE = AttachmentRegistry.<ItemStack>builder()
            .initializer(() -> ItemStack.EMPTY)
            .persistent(ItemStack.OPTIONAL_CODEC)
            .copyOnDeath()
            // 同步给附近所有玩家，别人也能看见你挂着的身份牌
            .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
            .buildAndRegister(ModRegistry.id("un_mission_badge"));

    private PlayerBadgeData() {
    }

    public static void init() {
    }

    public static ItemStack getBadge(Player player) {
        ItemStack stack = player.getAttachedOrElse(BADGE, ItemStack.EMPTY);
        if (stack != ItemStack.EMPTY && stack.isEmpty()) {
            player.setAttached(BADGE, ItemStack.EMPTY);
            stack = ItemStack.EMPTY;
        }
        return stack;
    }

    public static void setBadge(Player player, ItemStack stack) {
        player.setAttached(BADGE, stack == null || stack.isEmpty() ? ItemStack.EMPTY : stack);
    }

    /** 身上是不是戴着 UN 特派团身份牌。 */
    public static boolean isWorn(Player player) {
        return player != null && getBadge(player).getItem() instanceof UnMissionBadgeItem;
    }
}
