package io.github.itzlazynox67.secrets.dimensions;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.generator.ChunkGenerator;

import java.util.Random;

/** Procedural terrain generator for Disgrace and Honored. */
public final class DimensionChunkGenerator extends ChunkGenerator {
    public enum Type { DISGRACE, HONORED }

    private final Type type;

    public DimensionChunkGenerator(Type type) {
        this.type = type;
    }

    @Override
    public ChunkData generateChunkData(World world, Random random, int chunkX, int chunkZ, BiomeGrid biome) {
        ChunkData data = createChunkData(world);
        if (type == Type.DISGRACE) generateDisgrace(data, world, chunkX, chunkZ);
        else generateHonored(data, world, chunkX, chunkZ);
        return data;
    }

    private void generateDisgrace(ChunkData data, World world, int chunkX, int chunkZ) {
        int minY = world.getMinHeight();
        int maxY = Math.min(world.getMaxHeight() - 1, 240);
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = chunkX * 16 + lx;
                int z = chunkZ * 16 + lz;
                double hills = noise2(x * 0.006, z * 0.006) * 30
                        + noise2(x * 0.022, z * 0.022) * 9
                        + noise2(x * 0.075, z * 0.075) * 3;
                int surface = clamp(72 + (int) hills, minY + 18, maxY - 10);

                for (int y = minY; y <= surface; y++) {
                    boolean cave = y > minY + 5 && y < surface - 5
                            && noise3(x * 0.035, y * 0.045, z * 0.035) > 0.48;
                    if (cave) continue;

                    Material block;
                    int depth = surface - y;
                    if (y <= minY + 3) block = Material.BEDROCK;
                    else if (depth == 0) {
                        double patch = noise2(x * 0.06, z * 0.06);
                        block = patch > 0.35 ? Material.BLACKSTONE
                                : patch < -0.35 ? Material.SOUL_SOIL : Material.COBBLED_DEEPSLATE;
                    } else if (depth < 4) block = Material.BASALT;
                    else {
                        double vein = noise3(x * 0.11, y * 0.11, z * 0.11);
                        block = vein > 0.55 ? Material.TUFF
                                : vein < -0.55 ? Material.BLACKSTONE : Material.DEEPSLATE;
                    }
                    data.setBlock(lx, y, lz, block);
                }

                // Tall, broken basalt formations give the wasteland a distinct skyline.
                if (noise2(x * 0.04 + 811, z * 0.04 - 327) > 0.78) {
                    int height = 4 + (int) (Math.abs(noise2(x * 0.13, z * 0.13)) * 18);
                    for (int dy = 1; dy <= height && surface + dy < maxY; dy++) {
                        data.setBlock(lx, surface + dy, lz, dy > height - 3
                                ? Material.BASALT : Material.BLACKSTONE);
                    }
                }
            }
        }
    }

    private void generateHonored(ChunkData data, World world, int chunkX, int chunkZ) {
        int minY = Math.max(0, world.getMinHeight());
        int maxY = Math.min(300, world.getMaxHeight() - 1);
        int startX = chunkX * 16;
        int startZ = chunkZ * 16;

        // Each cell has one enormous continent. The 1,024-block spacing leaves
        // broad open sky between continents while supporting very large builds.
        int minCellX = Math.floorDiv(startX - 430, 1024);
        int maxCellX = Math.floorDiv(startX + 15 + 430, 1024);
        int minCellZ = Math.floorDiv(startZ - 430, 1024);
        int maxCellZ = Math.floorDiv(startZ + 15 + 430, 1024);

        for (int cellX = minCellX; cellX <= maxCellX; cellX++) {
            for (int cellZ = minCellZ; cellZ <= maxCellZ; cellZ++) {
                Island island = islandForCell(cellX, cellZ);
                for (int lx = 0; lx < 16; lx++) {
                    for (int lz = 0; lz < 16; lz++) {
                        int x = startX + lx;
                        int z = startZ + lz;
                        double dx = x - island.x;
                        double dz = z - island.z;
                        double distance = Math.sqrt(dx * dx + dz * dz);
                        if (distance > island.radius) continue;

                        double rolling = noise2(x * 0.012 + 300, z * 0.012 - 900) * 12
                                + noise2(x * 0.035, z * 0.035) * 4;
                        double edge = distance / island.radius;
                        int top = clamp(island.y + (int) rolling - (int) (edge * 7), minY + 15, maxY - 8);
                        int thickness = 18 + (int) ((1.0 - edge) * 42)
                                + (int) (Math.abs(noise2(x * 0.025 + 44, z * 0.025)) * 12);
                        int bottom = Math.max(minY + 4, top - thickness);

                        for (int y = bottom; y <= top; y++) {
                            int depth = top - y;
                            Material block;
                            if (depth == 0) block = Material.GRASS_BLOCK;
                            else if (depth <= 4) block = Material.DIRT;
                            else if (depth >= thickness - 3) block = Material.CALCITE;
                            else block = Material.STONE;
                            data.setBlock(lx, y, lz, block);
                        }

                        // Occasional natural pools on broad, flatter sections.
                        if (edge < 0.72 && edge > 0.25
                                && noise2(x * 0.07 + 700, z * 0.07 + 700) > 0.79
                                && top + 1 < maxY) {
                            data.setBlock(lx, top, lz, Material.SAND);
                            data.setBlock(lx, top + 1, lz, Material.WATER);
                        }

                        // Scattered tree groves, kept deterministic across chunk generation.
                        if (edge < 0.78 && edge > 0.12 && hash(x, 19, z) % 1700 == 0
                                && top + 8 < maxY) {
                            for (int dy = 1; dy <= 5; dy++) {
                                data.setBlock(lx, top + dy, lz, Material.CHERRY_LOG);
                            }
                            for (int ox = -2; ox <= 2; ox++) {
                                for (int oz = -2; oz <= 2; oz++) {
                                    for (int oy = 3; oy <= 7; oy++) {
                                        if (lx + ox >= 0 && lx + ox < 16 && lz + oz >= 0 && lz + oz < 16
                                                && Math.abs(ox) + Math.abs(oz) + Math.abs(oy - 5) <= 4) {
                                            data.setBlock(lx + ox, top + oy, lz + oz, Material.CHERRY_LEAVES);
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    public static SpawnPoint nearestHonoredSpawn(int x, int z) {
        int cellX = Math.floorDiv(x, 1024);
        int cellZ = Math.floorDiv(z, 1024);
        Island bestIsland = null;
        double bestDistance = Double.MAX_VALUE;
        for (int cx = cellX - 1; cx <= cellX + 1; cx++) {
            for (int cz = cellZ - 1; cz <= cellZ + 1; cz++) {
                Island candidate = islandForCell(cx, cz);
                double dx = x - candidate.x;
                double dz = z - candidate.z;
                double distance = dx * dx + dz * dz;
                if (distance < bestDistance) {
                    bestDistance = distance;
                    bestIsland = candidate;
                }
            }
        }
        return new SpawnPoint(bestIsland.x, bestIsland.z, bestIsland.y + 20);
    }

    public record SpawnPoint(int x, int z, int y) {}
    private record Island(int x, int z, int radius, int y) {}

    private static Island islandForCell(int cellX, int cellZ) {
        long seed = hash(cellX, 193, cellZ);
        int offsetX = (int) Math.floorMod(seed, 121) - 60;
        int offsetZ = (int) Math.floorMod(seed >>> 8, 121) - 60;
        int radius = 240 + (int) Math.floorMod(seed >>> 16, 181);
        int y = 112 + (int) Math.floorMod(seed >>> 24, 100);
        return new Island(cellX * 1024 + 512 + offsetX, cellZ * 1024 + 512 + offsetZ, radius, y);
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long hash(int x, int y, int z) {
        long h = x * 0x9E3779B97F4A7C15L;
        h ^= y * 0xC2B2AE3D27D4EB4FL;
        h ^= z * 0x165667B19E3779F9L;
        h ^= h >>> 30;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 27;
        h *= 0x94D049BB133111EBL;
        h ^= h >>> 31;
        return h;
    }

    private static double noise2(double x, double z) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double fx = fade(x - x0);
        double fz = fade(z - z0);
        double a = lerp(value(x0, 0, z0), value(x0 + 1, 0, z0), fx);
        double b = lerp(value(x0, 0, z0 + 1), value(x0 + 1, 0, z0 + 1), fx);
        return lerp(a, b, fz);
    }

    private static double noise3(double x, double y, double z) {
        int x0 = (int) Math.floor(x), y0 = (int) Math.floor(y), z0 = (int) Math.floor(z);
        double fx = fade(x - x0), fy = fade(y - y0), fz = fade(z - z0);
        double x00 = lerp(value(x0, y0, z0), value(x0 + 1, y0, z0), fx);
        double x10 = lerp(value(x0, y0 + 1, z0), value(x0 + 1, y0 + 1, z0), fx);
        double x01 = lerp(value(x0, y0, z0 + 1), value(x0 + 1, y0, z0 + 1), fx);
        double x11 = lerp(value(x0, y0 + 1, z0 + 1), value(x0 + 1, y0 + 1, z0 + 1), fx);
        return lerp(lerp(x00, x10, fy), lerp(x01, x11, fy), fz);
    }

    private static double value(int x, int y, int z) {
        return (hash(x, y, z) >>> 11) * 0x1.0p-52 - 1.0;
    }

    private static double fade(double t) { return t * t * (3.0 - 2.0 * t); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
}
