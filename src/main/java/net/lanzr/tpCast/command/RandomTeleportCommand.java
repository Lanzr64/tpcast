package net.lanzr.tpCast.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.lanzr.tpCast.api.TpCastPlayer;
import net.lanzr.tpCast.command.tools.CommandTools;
import net.lanzr.tpCast.config.Config;
import net.lanzr.tpCast.teleport.RandomTeleportService;
import net.lanzr.tpCast.teleport.TeleportCooldowns;
import net.lanzr.tpCast.teleport.TeleportService;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class RandomTeleportCommand {
    private RandomTeleportCommand() {
    }

    public static void register(RegisterCommandsEvent event) {
        CommandTools.registerWithPrefix(event, Commands.literal("rtp").executes(RANDOM_TELEPORT));
    }

    private static final TpCommand RANDOM_TELEPORT = new TpCommand() {
        @Override
        protected int execute(CommandContext<CommandSourceStack> ctx, TpCastPlayer tpPlayer) throws CommandSyntaxException {
            ServerPlayer player = tpPlayer.player;
            MinecraftServer server = ctx.getSource().getServer();
            long remaining = TeleportCooldowns.remainingRandom(server, System.currentTimeMillis());
            if (remaining > 0) {
                player.sendSystemMessage(Component.literal("全服随机传送冷却中，还需 "
                        + TeleportCooldowns.secondsRemaining(remaining) + " 秒"));
                return 0;
            }

            int minRadius = Config.RANDOM_TP_MIN_RADIUS.get();
            int maxRadius = Config.RANDOM_TP_MAX_RADIUS.get();
            if (minRadius >= maxRadius) {
                player.sendSystemMessage(Component.literal("随机传送配置错误：最大半径必须大于最小半径"));
                return 0;
            }

            ServerLevel level = server.getLevel(Level.OVERWORLD);
            if (level == null) {
                player.sendSystemMessage(Component.literal("无法找到主世界"));
                return 0;
            }
            BlockPos spawn = level.getSharedSpawnPos();
            int centerX = Config.RANDOM_TP_USE_WORLD_SPAWN.get() ? spawn.getX() : Config.RANDOM_TP_CENTER_X.get();
            int centerZ = Config.RANDOM_TP_USE_WORLD_SPAWN.get() ? spawn.getZ() : Config.RANDOM_TP_CENTER_Z.get();
            RandomTeleportService.Destination destination = RandomTeleportService.findDestination(level, centerX, centerZ,
                    minRadius, maxRadius);
            if (destination == null) {
                player.sendSystemMessage(Component.literal("随机传送失败：范围内没有可选坐标，或该方块列无法形成两格高的安全空间"));
                return 0;
            }
            Vec3 position = destination.position();
            if (!TeleportService.teleport(player, level, position.x, position.y, position.z)) {
                player.sendSystemMessage(Component.literal("随机传送失败"));
                return 0;
            }
            TeleportCooldowns.startRandom(server, System.currentTimeMillis());
            tpPlayer.tag.castOverload(Config.LEVEL_COST_RANDOM_TP.get().floatValue());
            player.sendSystemMessage(Component.literal("已随机传送至主世界 ("
                    + position.x + ", " + position.y + ", " + position.z + ")"
                    + (destination.placedStone() ? "；已在脚下放置一块石砖" : "")));
            tpPlayer.sendCoolDownInfoMsg();
            return 1;
        }
    };
}
