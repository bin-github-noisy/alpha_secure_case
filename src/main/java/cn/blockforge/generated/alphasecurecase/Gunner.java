package cn.blockforge.generated.alphasecurecase;

import net.minecraft.world.item.ItemStack;

/**
 * 会持枪射击的生物（敌对拾荒者与中立 UN 士兵）共用的数据接口。
 *
 * <p>射击 AI（{@link ScavengerGunGoal}）只通过这几个方法读写备弹和枪法，
 * 不关心实体是拾荒者还是 UN 士兵；谁实现它，谁就能在主手拿枪时自动开火。
 */
public interface Gunner {
    /** 还剩多少发备弹。 */
    int reserveAmmo();

    /** 从备弹里取走最多 wanted 发，返回实际取到的发数。 */
    int takeReserve(int wanted);

    /** 枪法系数：乘在射击手抖上的倍率，越小越准。 */
    float gunSkill();

    /** 枪和备弹都打光了。 */
    boolean isGunDry();

    void setGunDry(boolean dry);

    /** 主手拿的是不是枪（TaCZ 枪械或实现了其 IGun 接口的物品）。 */
    static boolean holdsGun(ItemStack stack) {
        return !stack.isEmpty() && ChestRigWheel.isTaczGun(stack);
    }
}
