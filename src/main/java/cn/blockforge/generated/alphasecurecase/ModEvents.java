package cn.blockforge.generated.alphasecurecase;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.gamerules.GameRules;

public final class ModEvents {
    /** 每隔多少 tick 扫一次玩家身上有没有体积超标的容器物品。 */
    private static final int SANITIZE_INTERVAL_TICKS = 20;

    /** 服务端线程卡住时由它把调用栈写进日志（正常游玩不输出任何东西）。 */
    private static final StallWatchdog SERVER_WATCHDOG = new StallWatchdog("服务端", "Server thread");

    private static int sanitizeTimer;

    private ModEvents() {
    }

    private static boolean keepInventory(ServerPlayer player) {
        GameRules rules = player.level().getGameRules();
        return Boolean.TRUE.equals(rules.get(GameRules.KEEP_INVENTORY));
    }

    /** 只有本模组这几种带储物格的物品才可能被套娃撑大，先按类型过滤，免得每 tick 编码全部物品。 */
    private static boolean isGuardedItem(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof ChestRigItem
                || stack.getItem() instanceof BackpackItem
                || stack.getItem() instanceof SecureCaseItem
                || stack.getItem() instanceof InjectorPouchItem);
    }

    /**
     * 玩家身上（背包格子、装备、背着的背包、装着的安全箱）如果有被套娃撑到超过
     * 物品 NBT 上限的物品，就地修回安全大小，避免客户端一收包就超 2MB 断开。
     */
    private static void sanitizePlayerItems(ServerPlayer player) {
        try {
            boolean changed = false;
            Inventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (!isGuardedItem(stack) || !ItemNbtGuard.tooBig(stack)) {
                    continue;
                }
                inventory.setItem(slot, ItemNbtGuard.sanitize(stack));
                changed = true;
            }
            ItemStack backpack = PlayerBackpackData.getBackpack(player);
            if (isGuardedItem(backpack) && ItemNbtGuard.tooBig(backpack)) {
                PlayerBackpackData.setBackpack(player, ItemNbtGuard.sanitize(backpack));
                changed = true;
            }
            ItemStack secureCase = PlayerSecureCaseData.getCase(player);
            if (isGuardedItem(secureCase) && ItemNbtGuard.tooBig(secureCase)) {
                PlayerSecureCaseData.setCase(player, ItemNbtGuard.sanitize(secureCase));
                changed = true;
            }
            if (changed) {
                InstalledItemSync.pushToClient(player);
                player.sendSystemMessage(Component.translatable("message.alpha_secure_case.item_trimmed")
                        .withStyle(ChatFormatting.RED));
            }
        } catch (Throwable ignored) {
            // 清理失败绝不能影响玩家进世界；最坏情况只是这一轮不清理
        }
    }

    /**
     * 区块加载完成回调可能跑在区块生成线程上。这里绝不能在非主线程碰方块实体：
     * 读箱子会触发战利品表填充，填充里的 setChanged 会 getChunkAt 阻塞等主线程，
     * 而主线程正在等这个区块生成完——两边互等就死锁。所以统一交给主线程去做。
     */
    private static void scheduleChunkSanitize(ServerLevel level, LevelChunk chunk) {
        if (level.getServer().isSameThread()) {
            sanitizeChunk(level, chunk);
            return;
        }
        ChunkPos pos = chunk.getPos();
        level.getServer().execute(() -> {
            // 主线程上只取已经加载好的区块（不阻塞）；没拿到就跳过，下次加载还会再来
            LevelChunk loaded = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            if (loaded != null) {
                sanitizeChunk(level, loaded);
            }
        });
    }

    /** 区块里所有方块实体（箱子、木桶等容器和仪式圈）中的超大物品修回安全大小；只能在主线程调用。 */
    private static void sanitizeChunk(ServerLevel level, LevelChunk chunk) {
        if (!level.getServer().isSameThread()) {
            return;
        }
        try {
            for (Object object : chunk.getBlockEntities().values()) {
                try {
                    if (object instanceof Container container) {
                        sanitizeContainer(container);
                    } else if (object instanceof RitualCircleBlockEntity circle) {
                        circle.sanitizeOfferings();
                    }
                } catch (Throwable ignored) {
                    // 单个方块实体出差错不影响其它方块实体，更不能卡住区块加载
                }
            }
        } catch (Throwable ignored) {
            // 读取方块实体列表本身出差错也不影响区块加载
        }
    }

    /** 先把要替换的格子都算好再一次性写回，避免改到一半时推送出去的 NBT 还是超标的。 */
    private static void sanitizeContainer(Container container) {
        // 战利品表还没填充的容器（箱子、木桶等）一读物品就会触发 LootTable.fill → setItem → setChanged →
        // getChunkAt 等主线程推进，在区块加载线程上会直接死锁；这类容器里还没人塞过东西，跳过即可
        if (container instanceof RandomizableContainer randomizable && randomizable.getLootTable() != null) {
            return;
        }
        int size = container.getContainerSize();
        List<Integer> slots = new ArrayList<>();
        List<ItemStack> replacements = new ArrayList<>();
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = container.getItem(slot);
            if (!isGuardedItem(stack) || !ItemNbtGuard.tooBig(stack)) {
                continue;
            }
            slots.add(slot);
            replacements.add(ItemNbtGuard.sanitize(stack));
        }
        if (slots.isEmpty()) {
            return;
        }
        for (int index = 0; index < slots.size(); index++) {
            container.setItem(slots.get(index), replacements.get(index));
        }
        container.setChanged();
    }

    public static void init() {
        // 死亡重生或切换维度时显式深拷贝安全箱（连同 item 的 container 组件里的箱内物品）。
        // 这样箱内物品和 keepInventory 规则完全无关：规则开或关、死亡掉落与否，安全箱内容都保留。
        ServerPlayerEvents.COPY_FROM.register((oldPlayer, newPlayer, alive) -> {
            ItemStack oldCase = oldPlayer.getAttachedOrElse(PlayerSecureCaseData.SECURE_CASE, ItemStack.EMPTY);
            if (!oldCase.isEmpty()) {
                newPlayer.setAttached(PlayerSecureCaseData.SECURE_CASE, oldCase.copy());
            }
            if (oldPlayer.getAttachedOrElse(PlayerSecureCaseData.FIRST_JOIN_GRANTED, Boolean.FALSE)) {
                newPlayer.setAttached(PlayerSecureCaseData.FIRST_JOIN_GRANTED, Boolean.TRUE);
            }
            // 背包不是安全箱：只有 keepInventory 规则打开时，重生才跟着保留（安全箱则始终保留）
            if (!alive && keepInventory(oldPlayer)) {
                ItemStack oldBackpack = PlayerBackpackData.getBackpack(oldPlayer);
                if (!oldBackpack.isEmpty()) {
                    PlayerBackpackData.setBackpack(newPlayer, oldBackpack.copy());
                }
            }
        });

        // 背包不走安全箱机制：正常规则下死亡时背包连同包内物品一起掉在死亡地点
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(entity instanceof ServerPlayer player) || keepInventory(player)) {
                return;
            }
            ItemStack backpack = PlayerBackpackData.getBackpack(player);
            if (backpack.isEmpty()) {
                return;
            }
            PlayerBackpackData.setBackpack(player, ItemStack.EMPTY);
            player.spawnAtLocation(player.level(), backpack);
        });

        // 防弹胸挂受击时只磨损两块防弹插板的耐久，插板耗尽碎裂移除，胸挂本身没有耐久
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, baseDamage, damageTaken, blocked) -> {
            if (damageTaken <= 0.0F) {
                return;
            }
            // 呼号电话召来的护卫：主人挨了打，附近跟着他的 UN 士兵一起盯上动手的人
            if (entity instanceof ServerPlayer player) {
                LivingEntity attacker = UnSoldierEntity.resolveAttacker(source);
                if (attacker != null && attacker != player && player.level() instanceof ServerLevel level) {
                    UnSoldierEntity.defendOwner(level, player, attacker);
                }
            }
            if (source.is(DamageTypeTags.BYPASSES_ARMOR)) {
                return;
            }
            if (entity instanceof ServerPlayer player) {
                ItemStack rig = player.getItemBySlot(EquipmentSlot.CHEST);
                if (!(rig.getItem() instanceof ChestRigItem) || !ChestRigItem.hasAnyPlate(rig)) {
                    return;
                }
                int wear = Math.max(1, (int) Math.ceil(damageTaken / 2.0F));
                ItemStack updated = ChestRigItem.wearPlates(rig, wear, player);
                if (updated != rig) {
                    player.setItemSlot(EquipmentSlot.CHEST, updated);
                    // 胸挂的插板耐久 / 碎裂要立刻反映到客户端和打开中的胸挂界面
                    InstalledItemSync.pushToClient(player);
                    if (player.containerMenu instanceof ChestRigMenu) {
                        InstalledItemSync.pushStorageSlots(player.containerMenu);
                    }
                }
            } else if (entity instanceof ScavengerEntity || entity instanceof UnSoldierEntity) {
                // 拾荒者与 UN 士兵身上那件胸挂同样会磨插板，插板打碎了护甲跟着掉。
                // 这里不再先查一遍 hasAnyPlate：wearPlates 自己会跳过空胸挂，省得每次中弹都把格子读两遍
                LivingEntity wearer = (LivingEntity) entity;
                ItemStack rig = wearer.getItemBySlot(EquipmentSlot.CHEST);
                if (!(rig.getItem() instanceof ChestRigItem)) {
                    return;
                }
                int wear = Math.max(1, (int) Math.ceil(damageTaken / 2.0F));
                ItemStack updated = ChestRigItem.wearPlates(rig, wear, null);
                if (updated != rig) {
                    wearer.setItemSlot(EquipmentSlot.CHEST, updated);
                    ChestRigArmor.apply(wearer);
                }
            }
        });

        // 区块加载时清一遍方块实体里的超大物品（旧存档里已经套娃塞爆的物品靠这一步救回来）
        ServerChunkEvents.CHUNK_LOAD.register((world, chunk, newFullStatus) -> scheduleChunkSanitize(world, chunk));

        // 每 tick 按当前安装的安全箱校正负重带来的移速惩罚（卸下/更换后一 tick 内恢复）
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            // 心跳：服务端线程每 tick 都会走到这里，看门狗据此判断它有没有卡住
            SERVER_WATCHDOG.heartbeat();
            boolean sanitizeNow = ++sanitizeTimer >= SANITIZE_INTERVAL_TICKS;
            if (sanitizeNow) {
                sanitizeTimer = 0;
            }
            for (Object object : server.getPlayerList().getPlayers()) {
                if (object instanceof ServerPlayer player) {
                    SecureCaseWeight.apply(player);
                    ChestRigArmor.apply(player);
                    ChestRigEffects.apply(player);
                    CommRadar.tick(player);
                    DspRadioItem.tickPlayer(player);
                    // 创造 / 生存互切时把已安装的安全箱、背包整份重推给客户端，冲掉本地残留的假物品
                    InstalledItemSync.tick(player);
                    if (sanitizeNow) {
                        sanitizePlayerItems(player);
                    }
                }
            }
            // UN 驻防村庄：每秒推进一次进攻进度、补驻军、给戴身份牌的玩家发 HUD 状态
            if (sanitizeNow) {
                UnVillageGarrison.tick(server);
            }
        });

        // 潜行 + 空手右键：把脖子上的 UN 特派团身份牌摘下来放回背包
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (!(level instanceof ServerLevel serverLevel) || !player.isShiftKeyDown()
                    || !player.getItemInHand(hand).isEmpty() || !PlayerBadgeData.isWorn(player)) {
                return InteractionResult.PASS;
            }
            UnMissionBadgeItem.remove(serverLevel, player);
            return InteractionResult.SUCCESS;
        });

        // 服务端线程的卡死看门狗：只在游玩期间运行，退出时停掉
        ServerLifecycleEvents.SERVER_STARTED.register(server -> SERVER_WATCHDOG.start());
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> SERVER_WATCHDOG.stop());

        // 断开连接后丢掉游戏模式记录，免得这个 map 随玩家数量一直涨
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            InstalledItemSync.forget(handler.player.getUUID());
        });

        // 初次进入存档（每个玩家只发一次）时赠送并安装数据文件里选中作为初始的安全箱
        ServerPlayerEvents.JOIN.register(player -> {
            // 进服先修一遍身上可能超标的容器物品，免得一上来就被客户端 NBT 上限踢下去
            sanitizePlayerItems(player);
            if (player.getAttachedOrElse(PlayerSecureCaseData.FIRST_JOIN_GRANTED, Boolean.FALSE)) {
                return;
            }
            player.setAttached(PlayerSecureCaseData.FIRST_JOIN_GRANTED, Boolean.TRUE);
            SecureCaseDefinition starter = ModRegistry.starterCase();
            if (starter != null) {
                ItemStack starterStack = new ItemStack(starter.item());
                if (!PlayerSecureCaseData.isInstalled(player)) {
                    PlayerSecureCaseData.setCase(player, starterStack);
                }
                player.sendSystemMessage(Component.translatable("message.alpha_secure_case.granted",
                        starterStack.getHoverName(), starter.sizeLabel())
                        .withStyle(ChatFormatting.GOLD));
            }
            // 开局和 Alpha 安全箱一起发放数据里标了 grant_on_first_join 的那只背包，直接背在背包槽里
            BackpackDefinition starterBackpack = BackpackRegistry.starter();
            if (starterBackpack != null && !PlayerBackpackData.isInstalled(player)) {
                ItemStack satchelStack = new ItemStack(starterBackpack.item());
                PlayerBackpackData.setBackpack(player, satchelStack);
                player.sendSystemMessage(Component.translatable("message.alpha_secure_case.satchel_granted",
                        satchelStack.getHoverName(), starterBackpack.sizeLabel())
                        .withStyle(ChatFormatting.GOLD));
            }
        });
    }
}
