package cn.blockforge.generated.alphasecurecase.mixin.client;

import cn.blockforge.generated.alphasecurecase.client.BackpackRenderStateAccess;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.Item;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** 给所有生物渲染状态加背包、防弹胸挂、头盔与身份牌的物品渲染状态字段，只有玩家会用到。 */
@Mixin(LivingEntityRenderState.class)
public abstract class LivingEntityRenderStateMixin implements BackpackRenderStateAccess {
    @Unique
    private ItemStackRenderState alphaSecureCase$backpackRenderState;
    @Unique
    private Item alphaSecureCase$backpackItem;
    @Unique
    private ItemStackRenderState alphaSecureCase$chestRigRenderState;
    @Unique
    private Item alphaSecureCase$chestRigItem;
    @Unique
    private ItemStackRenderState alphaSecureCase$helmetRenderState;
    @Unique
    private Item alphaSecureCase$helmetItem;
    @Unique
    private ItemStackRenderState alphaSecureCase$badgeRenderState;
    @Unique
    private Item alphaSecureCase$badgeItem;

    @Override
    public Item alphaSecureCase$getBackpackItem() {
        return this.alphaSecureCase$backpackItem;
    }

    @Override
    public void alphaSecureCase$setBackpackItem(Item backpackItem) {
        this.alphaSecureCase$backpackItem = backpackItem;
    }

    @Override
    public ItemStackRenderState alphaSecureCase$getBackpackRenderState() {
        if (this.alphaSecureCase$backpackRenderState == null) {
            this.alphaSecureCase$backpackRenderState = new ItemStackRenderState();
        }
        return this.alphaSecureCase$backpackRenderState;
    }

    @Override
    public Item alphaSecureCase$getChestRigItem() {
        return this.alphaSecureCase$chestRigItem;
    }

    @Override
    public void alphaSecureCase$setChestRigItem(Item chestRigItem) {
        this.alphaSecureCase$chestRigItem = chestRigItem;
    }

    @Override
    public ItemStackRenderState alphaSecureCase$getChestRigRenderState() {
        if (this.alphaSecureCase$chestRigRenderState == null) {
            this.alphaSecureCase$chestRigRenderState = new ItemStackRenderState();
        }
        return this.alphaSecureCase$chestRigRenderState;
    }

    @Override
    public Item alphaSecureCase$getHelmetItem() {
        return this.alphaSecureCase$helmetItem;
    }

    @Override
    public Item alphaSecureCase$getBadgeItem() {
        return this.alphaSecureCase$badgeItem;
    }

    @Override
    public void alphaSecureCase$setBadgeItem(Item badgeItem) {
        this.alphaSecureCase$badgeItem = badgeItem;
    }

    @Override
    public ItemStackRenderState alphaSecureCase$getBadgeRenderState() {
        if (this.alphaSecureCase$badgeRenderState == null) {
            this.alphaSecureCase$badgeRenderState = new ItemStackRenderState();
        }
        return this.alphaSecureCase$badgeRenderState;
    }

    @Override
    public void alphaSecureCase$setHelmetItem(Item helmetItem) {
        this.alphaSecureCase$helmetItem = helmetItem;
    }

    @Override
    public ItemStackRenderState alphaSecureCase$getHelmetRenderState() {
        if (this.alphaSecureCase$helmetRenderState == null) {
            this.alphaSecureCase$helmetRenderState = new ItemStackRenderState();
        }
        return this.alphaSecureCase$helmetRenderState;
    }
}
