package cn.blockforge.generated.alphasecurecase;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/**
 * 野外生成热开关的命令入口：
 *
 * <pre>
 * /alphasecure spawn                        查看两个开关现在的状态
 * /alphasecure spawn status                 同上
 * /alphasecure spawn &lt;scavenger|un_soldier|all&gt; &lt;on|off|toggle&gt;
 * </pre>
 *
 * <p>需要 OP（权限等级 2），改的是 {@link SpawnSwitch} 里那份和「野外生成开关」物品共用的状态，
 * 改完立刻生效，下一次刷怪判定就按新状态走。</p>
 */
public final class SpawnSwitchCommands {
    /** 两个能单独开关的目标。 */
    private enum Target {
        SCAVENGER,
        UN_SOLDIER,
        ALL
    }

    /** 对开关做的动作。 */
    private enum Action {
        ON,
        OFF,
        TOGGLE
    }

    private SpawnSwitchCommands() {
    }

    public static void init() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                register(dispatcher));
    }

    private static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(command("alphasecure"));
        dispatcher.register(command("asc"));
    }

    /** 一条完整的命令树；注册两次（完整名 + 短名）时各建一棵，节点不能共用。 */
    private static LiteralArgumentBuilder<CommandSourceStack> command(String name) {
        return Commands.literal(name)
                .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(context -> usage(context.getSource()))
                .then(Commands.literal("spawn")
                        .executes(context -> status(context.getSource()))
                        .then(Commands.literal("status")
                                .executes(context -> status(context.getSource())))
                        .then(target("scavenger", Target.SCAVENGER))
                        .then(target("un_soldier", Target.UN_SOLDIER))
                        .then(target("all", Target.ALL)));
    }

    /** 一个目标下面的 on / off / toggle 三个子节点。 */
    private static ArgumentBuilder<CommandSourceStack, ?> target(String name, Target target) {
        return Commands.literal(name)
                .then(Commands.literal("on")
                        .executes(context -> apply(context.getSource(), target, Action.ON)))
                .then(Commands.literal("off")
                        .executes(context -> apply(context.getSource(), target, Action.OFF)))
                .then(Commands.literal("toggle")
                        .executes(context -> apply(context.getSource(), target, Action.TOGGLE)));
    }

    /** 只敲了 {@code /alphasecure} 没带子命令：先报当前状态，再说一句怎么用。 */
    private static int usage(CommandSourceStack source) {
        status(source);
        source.sendSuccess(() -> Component.translatable("message.alpha_secure_case.spawn_usage")
                .withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    /** 把状态回显给命令使用者。 */
    private static int status(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("message.alpha_secure_case.spawn_status",
                SpawnSwitch.stateText(SpawnSwitch.scavengerEnabled()),
                SpawnSwitch.stateText(SpawnSwitch.unSoldierEnabled())), false);
        return 1;
    }

    /** 按目标 + 动作改开关，改完把新状态说一遍。 */
    private static int apply(CommandSourceStack source, Target target, Action action) {
        boolean scavenger = SpawnSwitch.scavengerEnabled();
        boolean unSoldier = SpawnSwitch.unSoldierEnabled();
        boolean nextScavenger = switch (target) {
            case SCAVENGER, ALL -> action == Action.TOGGLE ? !scavenger : action == Action.ON;
            case UN_SOLDIER -> scavenger;
        };
        boolean nextUnSoldier = switch (target) {
            case UN_SOLDIER, ALL -> action == Action.TOGGLE ? !unSoldier : action == Action.ON;
            case SCAVENGER -> unSoldier;
        };
        SpawnSwitch.setScavenger(source.getServer(), nextScavenger);
        SpawnSwitch.setUnSoldier(source.getServer(), nextUnSoldier);
        report(source, target);
        return 1;
    }

    /** 回显这次改动涉及的目标的新状态。 */
    private static void report(CommandSourceStack source, Target target) {
        Component scavenger = SpawnSwitch.stateText(SpawnSwitch.scavengerEnabled());
        Component unSoldier = SpawnSwitch.stateText(SpawnSwitch.unSoldierEnabled());
        switch (target) {
            case SCAVENGER -> source.sendSuccess(() ->
                    Component.translatable("message.alpha_secure_case.spawn_set_scavenger", scavenger)
                            .withStyle(ChatFormatting.AQUA), true);
            case UN_SOLDIER -> source.sendSuccess(() ->
                    Component.translatable("message.alpha_secure_case.spawn_set_un_soldier", unSoldier)
                            .withStyle(ChatFormatting.AQUA), true);
            case ALL -> source.sendSuccess(() ->
                    Component.translatable("message.alpha_secure_case.spawn_set_all", scavenger, unSoldier)
                            .withStyle(ChatFormatting.AQUA), true);
        }
    }

}
