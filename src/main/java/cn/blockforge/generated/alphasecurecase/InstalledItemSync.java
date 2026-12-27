package cn.blockforge.generated.alphasecurecase;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

/**
 * 安全箱槽和背包槽里装的是「装着东西的容器」：箱内 / 包内物品由服务端单方面维护，
 * 客户端那份只是镜像。镜像一旦和服务端走岔（客户端本地预测、或副本滞后回推），
 * 玩家就会看到「格子里有东西、拿出来却什么都没有」的假物品。
 * 这个类负责在关键节点把服务端的真实内容再强推一次给客户端，把两边拉齐。
 */
public final class InstalledItemSync {
    /** 记录每个玩家上次的游戏模式，用来发现创造 / 生存互切。 */
    private static final Map<UUID, GameType> LAST_GAME_MODE = new HashMap<>();

    private InstalledItemSync() {
    }

    /**
     * 把已安装的安全箱 / 背包重推给客户端。
     * 做法是把服务端记的「客户端手上应该有什么」置成一个必然对不上的哨兵物品，
     * 原版每 tick 都会对当前打开的菜单做一次 broadcastChanges（ServerPlayer.tick），
     * 发现记录值和真实值对不上就会把真实内容补发过去 —— 即使服务端槽位是空的也一样，
     * 客户端本地残留的假物品会被服务端的真实内容盖掉。
     *
     * 注意这里故意不自己调用 broadcastChanges：那几个调用点都在处理客户端数据包的函数里
     * （原版 handleContainerClick 自己刚广播完），在发包途中再手工广播一次容易和
     * 菜单的状态号、监听器搅在一起。交给下一 tick 的原版广播同样一个 tick 内到位，稳得多。
     */
    public static void pushToClient(ServerPlayer player) {
        for (int index = 0; index < player.inventoryMenu.slots.size(); index++) {
            Slot slot = player.inventoryMenu.slots.get(index);
            if (slot instanceof SecureCaseSlot || slot instanceof BackpackSlot
                    || slot.getItem().getItem() instanceof ChestRigItem) {
                player.inventoryMenu.setRemoteSlot(index, new ItemStack(Items.BEDROCK));
            }
        }
    }

    /**
     * 把打开中的背包 / 安全箱 / 针剂包 / 胸挂界面的储物格整份重推一次给客户端。
     *
     * 原版处理完一次点击后只按差分补发：客户端在这份点击包里上报了「我预测出来的状态」，
     * 服务端记下这份状态，两边看着一致就一个字节都不发。可这些格子的真实内容存在
     * 物品组件里，客户端本地那份镜像一旦被服务端同步回来的旧副本盖掉，预测结果就没了，
     * 而服务端还以为客户端有 —— 东西就这么凭空消失（生存模式表现成"放不进去"，
     * 创造模式表现成"放进去又不见了"）。这里把储物格的记录状态打脏，下一 tick 由
     * 原版广播把真实内容补发回去（同上，不在发包途中手工广播）。
     */
    public static void pushStorageSlots(AbstractContainerMenu menu) {
        for (int index = 0; index < menu.slots.size(); index++) {
            Slot slot = menu.slots.get(index);
            if (slot instanceof BackpackStorageSlot || slot instanceof SecureCaseStorageSlot
                    || slot instanceof PouchStorageSlot || slot instanceof ChestRigSlot) {
                menu.setRemoteSlot(index, new ItemStack(Items.BEDROCK));
            }
        }
    }

    /**
     * 每 tick 检查一次游戏模式：切模式的瞬间正是假物品现形的时刻，
     * 这里主动把服务端内容推回去，旧存档里残留的客户端假物品也会被冲掉。
     */
    public static void tick(ServerPlayer player) {
        GameType current = player.gameMode();
        GameType last = LAST_GAME_MODE.put(player.getUUID(), current);
        if (last != null && last != current) {
            pushToClient(player);
        }
    }

    /** 玩家下线后丢掉模式记录，免得这张表一直涨。 */
    public static void forget(UUID playerId) {
        LAST_GAME_MODE.remove(playerId);
    }
}
