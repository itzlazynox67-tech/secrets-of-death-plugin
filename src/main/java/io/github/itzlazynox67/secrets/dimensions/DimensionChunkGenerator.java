package io.github.itzlazynox67.secrets.dimensions;

import org.bukkit.Material;
import org.bukkit.block.Biome;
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
        if (type == Type.DISGRACE) generateDisgrace(data, world, chunkX, chunkZ, biome);
        else generateHonored(data, world, chunkX, chunkZ);
        return data;
    }

    private void generateDisgrace(ChunkData data, World world, int chunkX, int chunkZ, BiomeGrid biome) {
        int minY = world.getMinHeight();
        int maxY = Math.min(world.getMaxHeight() - 1, 240);
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = chunkX * 16 + lx;
                int z = chunkZ * 16 + lz;
                double continental = noise2(x * 0.0018 + 1200, z * 0.0018 - 800);
                // Disgrace should feel like a broad, walkable dark world rather than
                // a jagged cave field: keep elevation changes gentle and rolling.
                double hills = noise2(x * 0.003, z * 0.003) * 4.5
                        + noise2(x * 0.012, z * 0.012) * 1.6
                        + noise2(x * 0.035, z * 0.035) * 0.8;
                double ridge = (1.0 - Math.abs(noise2(x * 0.004 - 400, z * 0.004 + 900))) * 1.0;
                int surface = clamp(68 + (int) hills + (int) (continental * 4) + (int) ridge,
                        minY + 18, maxY - 12);

                double biomeNoise = noise2(x * 0.0012 + 500, z * 0.0012 + 500);
                Biome chosenBiome = biomeNoise > 0.42 ? Biome.DARK_FOREST
                        : biomeNoise < -0.38 ? Biome.SWAMP
                        : noise2(x * 0.003 + 90, z * 0.003 - 40) > 0.2
                        ? Biome.OLD_GROWTH_PINE_TAIGA : Biome.DEEP_DARK;
                biome.setBiome(lx, lz, chosenBiome);

                for (int y = minY; y <= surface; y++) {
                    int depth = surface - y;
                    // Keep caves uncommon, smaller, and well below the surface so
                    // the landscape remains mostly solid and easy to traverse.
                    boolean cave = y > minY + 8 && y < surface - 12
                            && noise3(x * 0.027, y * 0.038, z * 0.027) > 0.88
                            && noise3(x * 0.061 + 30, y * 0.052, z * 0.061 - 30) > 0.42;
                    if (cave) continue;
                    Material block;
                    if (y <= minY + 3) block = Material.BEDROCK;
                    else if (depth == 0) {
                        double patch = noise2(x * 0.045 + 33, z * 0.045 - 77);
                        if (chosenBiome == Biome.SWAMP) block = patch > 0.2 ? Material.MUD : Material.GRASS_BLOCK;
                        else if (chosenBiome == Biome.DEEP_DARK) block = patch > 0.25 ? Material.SCULK : Material.PODZOL;
                        else block = patch > 0.48 ? Material.MOSS_BLOCK
                                : patch < -0.42 ? Material.COARSE_DIRT : Material.PODZOL;
                    } else if (depth <= 3) {
                        block = chosenBiome == Biome.SWAMP ? Material.MUD
                                : depth == 1 ? Material.ROOTED_DIRT : Material.DIRT;
                    } else if (depth < 9) {
                        block = noise3(x * 0.08, y * 0.08, z * 0.08) > 0.62
                                ? Material.TUFF : Material.STONE;
                    } else {
                        double vein = noise3(x * 0.105, y * 0.105, z * 0.105);
                        block = vein > 0.62 ? Material.TUFF
                                : vein < -0.62 ? Material.ANDESITE : Material.DEEPSLATE;
                    }
                    data.setBlock(lx, y, lz, block);
                }

                if (surface < 61 && surface + 1 < maxY
                        && noise2(x * 0.025 + 170, z * 0.025 - 170) > 0.12) {
                    for (int wy = surface + 1; wy <= 61; wy++) data.setBlock(lx, wy, lz, Material.WATER);
                    data.setBlock(lx, surface, lz, Material.MUD);
                }

                if (lx >= 2 && lx <= 13 && lz >= 2 && lz <= 13
                        && chosenBiome != Biome.DEEP_DARK
                        && Math.floorMod(hash(x, 71, z), 145) == 0
                        && surface + 11 < maxY) {
                    int trunk = 5 + (int) Math.floorMod(hash(x, 72, z), 3);
                    Material log = chosenBiome == Biome.SWAMP ? Material.DARK_OAK_LOG : Material.SPRUCE_LOG;
                    Material leaves = chosenBiome == Biome.SWAMP ? Material.DARK_OAK_LEAVES : Material.SPRUCE_LEAVES;
                    for (int dy = 1; dy <= trunk; dy++) data.setBlock(lx, surface + dy, lz, log);
                    for (int dy = trunk - 2; dy <= trunk + 2; dy++) {
                        int radius = dy >= trunk + 1 ? 1 : 2;
                        for (int ox = -radius; ox <= radius; ox++) {
                            for (int oz = -radius; oz <= radius; oz++) {
                                if (lx + ox < 0 || lx + ox > 15 || lz + oz < 0 || lz + oz > 15) continue;
                                if (Math.abs(ox) + Math.abs(oz) > radius * 2 - 1) continue;
                                if (data.getType(lx + ox, surface + dy, lz + oz).isAir()) {
                                    data.setBlock(lx + ox, surface + dy, lz + oz, leaves);
                                }
                            }
                        }
                    }
                }

                if (Math.floorMod(hash(x, 91, z), 1300) == 0 && surface + 3 < maxY) {
                    int height = 1 + (int) Math.floorMod(hash(x, 92, z), 3);
                    for (int dy = 1; dy <= height; dy++) {
                        data.setBlock(lx, surface + dy, lz,
                                dy == height ? Material.MOSSY_COBBLESTONE : Material.COBBLED_DEEPSLATE);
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
        int minCellX = Math.floorDiv(startX - 490, 1024);
        int maxCellX = Math.floorDiv(startX + 15 + 430, 1024);
        int minCellZ = Math.floorDiv(startZ - 490, 1024);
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
