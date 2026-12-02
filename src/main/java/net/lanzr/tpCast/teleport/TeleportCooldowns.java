package net.lanzr.tpCast.teleport;

import net.lanzr.tpCast.api.tpCastTag;
import net.minecraft.server.MinecraftServer;

import java.util.Map;
import java.util.WeakHashMap;

/** Short command cooldowns, separate from the overload system. */
public final class TeleportCooldowns {
    private static final long DURATION_MILLIS = 10_000L;
    private static final Map<MinecraftServer, Long> RANDOM_COOLDOWN_UNTIL = new WeakHashMap<>();

    private TeleportCooldowns() {
    }

    public static long remainingBack(tpCastTag tag, long now) {
        return remaining(tag.getBackCommandCooldownUntil(), now);
    }

    public static void startBack(tpCastTag tag, long now) {
        tag.setBackCommandCooldownUntil(now + DURATION_MILLIS);
    }

    public static long remainingRandom(MinecraftServer server, long now) {
        return remaining(RANDOM_COOLDOWN_UNTIL.getOrDefault(server, 0L), now);
    }

    public static void startRandom(MinecraftServer server, long now) {
        RANDOM_COOLDOWN_UNTIL.put(server, now + DURATION_MILLIS);
    }

    public static long secondsRemaining(long milliseconds) {
        return (milliseconds + 999L) / 1_000L;
    }

    private static long remaining(long until, long now) {
        return Math.max(0L, until - now);
    }
}
