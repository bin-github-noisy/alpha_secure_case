package cn.blockforge.generated.alphasecurecase.client;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.Item;

/**
 * 给玩家渲染状态挂上背包、防弹胸挂、头盔和 UN 身份牌的物品模型渲染状态，
 * 让 RenderLayer 在渲染角色背后 / 胸前 / 头上时直接提交已经解析好的物品模型。
 */
public interface BackpackRenderStateAccess {
    ItemStackRenderState alphaSecureCase$getBackpackRenderState();

    Item alphaSecureCase$getBackpackItem();

    void alphaSecureCase$setBackpackItem(Item backpackItem);

    ItemStackRenderState alphaSecureCase$getChestRigRenderState();

    Item alphaSecureCase$getChestRigItem();

    void alphaSecureCase$setChestRigItem(Item chestRigItem);

    ItemStackRenderState alphaSecureCase$getHelmetRenderState();

    Item alphaSecureCase$getHelmetItem();

    void alphaSecureCase$setHelmetItem(Item helmetItem);

    ItemStackRenderState alphaSecureCase$getBadgeRenderState();

    Item alphaSecureCase$getBadgeItem();

    void alphaSecureCase$setBadgeItem(Item badgeItem);
}
