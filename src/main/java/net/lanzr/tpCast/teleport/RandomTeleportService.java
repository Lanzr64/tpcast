package net.lanzr.tpCast.teleport;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.phys.Vec3;

import java.util.concurrent.ThreadLocalRandom;

/** Chooses one column in the configured annulus and finds or creates a safe landing in it. */
public final class RandomTeleportService {
    private static final int COORDINATE_DRAWS = 1024;

    public record Destination(Vec3 position, boolean placedStone) {
    }

    private RandomTeleportService() {
    }

    public static Destination findDestination(ServerLevel level, int centerX, int centerZ,
                                              int minRadius, int maxRadius) {
        if (minRadius < 0 || maxRadius <= minRadius) return null;
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double minSquared = (double) minRadius * minRadius;
        double maxSquared = (double) maxRadius * maxRadius;
        BlockPos column = null;
        for (int draw = 0; draw < COORDINATE_DRAWS; draw++) {
            double radius = Math.sqrt(minSquared + random.nextDouble() * (maxSquared - minSquared));
            double angle = random.nextDouble() * 2.0 * Math.PI;
            long x = (long) Math.floor(centerX + Math.cos(angle) * radius);
            long z = (long) Math.floor(centerZ + Math.sin(angle) * radius);
            if (x < Integer.MIN_VALUE || x > Integer.MAX_VALUE || z < Integer.MIN_VALUE || z > Integer.MAX_VALUE
                    || distanceSquared(x, z, centerX, centerZ) < minSquared
                    || distanceSquared(x, z, centerX, centerZ) > maxSquared) continue;
            BlockPos candidate = new BlockPos((int) x, level.getMinBuildHeight(), (int) z);
            if (!level.getWorldBorder().isWithinBounds(candidate)) continue;
            column = candidate;
            break;
        }
        if (column == null) {
            column = findBorderFallback(level, centerX, centerZ, minSquared, maxSquared, random);
        }
        if (column == null) return null;
        return findVerticalLanding(level, column.getX(), column.getZ());
    }

    private static BlockPos findBorderFallback(ServerLevel level, int centerX, int centerZ,
                                               double minSquared, double maxSquared, ThreadLocalRandom random) {
        WorldBorder border = level.getWorldBorder();
        long minX = (long) Math.floor(border.getMinX());
        long maxX = (long) Math.ceil(border.getMaxX()) - 1;
        long minZ = (long) Math.floor(border.getMinZ());
        long maxZ = (long) Math.ceil(border.getMaxZ()) - 1;
        if (minX > maxX || minZ > maxZ) return null;

        long nearX = Math.max(minX, Math.min(maxX, centerX));
        long nearZ = Math.max(minZ, Math.min(maxZ, centerZ));
        if (distanceSquared(nearX, nearZ, centerX, centerZ) > maxSquared) return null;

        long[][] corners = {{minX, minZ}, {minX, maxZ}, {maxX, minZ}, {maxX, maxZ}};
        int first = random.nextInt(corners.length);
        for (int i = 0; i < corners.length; i++) {
            long[] far = corners[(first + i) % corners.length];
            double farDistance = distanceSquared(far[0], far[1], centerX, centerZ);
            if (farDistance < minSquared) continue;

            double low = 0;
            double high = 1;
            double target = minSquared + random.nextDouble()
                    * (Math.min(maxSquared, farDistance) - minSquared);
            for (int step = 0; step < 48; step++) {
                double middle = (low + high) / 2;
                double mx = nearX + (far[0] - nearX) * middle;
                double mz = nearZ + (far[1] - nearZ) * middle;
                if (distanceSquared(mx, mz, centerX, centerZ) < target) low = middle;
                else high = middle;
            }
            long x = Math.round(nearX + (far[0] - nearX) * high);
            long z = Math.round(nearZ + (far[1] - nearZ) * high);
            for (int radius = 0; radius <= 4; radius++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                        long candidateX = x + dx;
                        long candidateZ = z + dz;
                        if (candidateX < minX || candidateX > maxX || candidateZ < minZ || candidateZ > maxZ
                                || candidateX < Integer.MIN_VALUE || candidateX > Integer.MAX_VALUE
                                || candidateZ < Integer.MIN_VALUE || candidateZ > Integer.MAX_VALUE) continue;
                        double distance = distanceSquared(candidateX, candidateZ, centerX, centerZ);
                        if (distance < minSquared || distance > maxSquared) continue;
                        BlockPos column = new BlockPos((int) candidateX, level.getMinBuildHeight(), (int) candidateZ);
                        if (border.isWithinBounds(column)) return column;
                    }
                }
            }
        }
        return null;
    }

    private static double distanceSquared(double x, double z, double centerX, double centerZ) {
        double dx = x - centerX;
        double dz = z - centerZ;
        return dx * dx + dz * dz;
    }

    private static Destination findVerticalLanding(ServerLevel level, int x, int z) {
        level.getChunk(x >> 4, z >> 4);
        int minY = level.getMinBuildHeight();
        int maxGroundY = level.getMaxBuildHeight() - 3;
        if (maxGroundY < minY) return null;

        int topBlockY = Integer.MIN_VALUE;
        for (int y = level.getMaxBuildHeight() - 1; y >= minY; y--) {
            BlockPos ground = new BlockPos(x, y, z);
            if (topBlockY == Integer.MIN_VALUE && !level.getBlockState(ground).isAir()) topBlockY = y;
            if (y > maxGroundY) continue;
            Vec3 landing = safeLanding(level, ground);
            if (landing != null) return new Destination(landing, false);
        }

        BlockPos fallback = findStoneLocation(level, x, z, topBlockY, minY, maxGroundY);
        if (fallback == null || !level.setBlockAndUpdate(fallback, Blocks.STONE_BRICKS.defaultBlockState())) return null;
        Vec3 landing = safeLanding(level, fallback);
        return landing == null ? null : new Destination(landing, true);
    }

    private static BlockPos findStoneLocation(ServerLevel level, int x, int z,
                                              int topBlockY, int minY, int maxGroundY) {
        if (topBlockY == Integer.MIN_VALUE) {
            int y = Math.max(minY, Math.min(maxGroundY, level.getSeaLevel()));
            BlockPos emptyColumn = new BlockPos(x, y, z);
            return canPlaceStone(level, emptyColumn) ? emptyColumn : null;
        }

        if (topBlockY <= maxGroundY) {
            BlockPos surface = new BlockPos(x, topBlockY, z);
            if (canPlaceStone(level, surface)) return surface;
            BlockPos aboveSurface = surface.above();
            if (topBlockY + 1 <= maxGroundY && canPlaceStone(level, aboveSurface)) return aboveSurface;
        }
        for (int y = Math.min(topBlockY - 1, maxGroundY); y >= minY; y--) {
            BlockPos candidate = new BlockPos(x, y, z);
            if (canPlaceStone(level, candidate)) return candidate;
        }
        return null;
    }

    private static boolean canPlaceStone(ServerLevel level, BlockPos groundPos) {
        BlockState ground = level.getBlockState(groundPos);
        if (!ground.isAir() && !ground.canBeReplaced()) return false;
        return isClearBody(level, groundPos.above()) && isClearBody(level, groundPos.above(2));
    }

    private static boolean isClearBody(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getCollisionShape(level, pos).isEmpty()
                && state.getFluidState().isEmpty()
                && !isHazard(state);
    }

    private static Vec3 safeLanding(ServerLevel level, BlockPos groundPos) {
        BlockState ground = level.getBlockState(groundPos);
        if (isHazard(ground)
                || !SafePositionFinder.isSafeStand(level, groundPos)
                || isHazard(level.getBlockState(groundPos.above()))
                || isHazard(level.getBlockState(groundPos.above(2)))) return null;
        double top = ground.getCollisionShape(level, groundPos).max(Direction.Axis.Y);
        if (top <= 0 || top > 1) return null;
        return new Vec3(groundPos.getX() + 0.5, groundPos.getY() + top, groundPos.getZ() + 0.5);
    }

    private static boolean isHazard(BlockState state) {
        return state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.COBWEB);
    }
}
