
package me.giuca002.roads;

import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;

public final class TerrainGrid {

    public static final int SIZE = 16;

    private final int[][] heights = new int[SIZE][SIZE];
    private final int[][] surfaceHeights = new int[SIZE][SIZE];
    private final int[][] bridgeHeights = new int[SIZE][SIZE];

    private final double[][] costs = new double[SIZE][SIZE];

    private final boolean[][] walkable = new boolean[SIZE][SIZE];
    private final boolean[][] bridgeCells = new boolean[SIZE][SIZE];

    private final int chunkX;
    private final int chunkZ;

    public TerrainGrid(World world, Chunk chunk) {
        chunkX = chunk.getX() * SIZE;
        chunkZ = chunk.getZ() * SIZE;

        for (int x = 0; x < SIZE; x++) {
            for (int z = 0; z < SIZE; z++) {

                int worldX = chunkX + x;
                int worldZ = chunkZ + z;

                Block surface = findTopSurface(
                        world,
                        worldX,
                        worldZ
                );

                if (surface == null) {
                    walkable[x][z] = false;
                    costs[x][z] = 1000.0;
                    bridgeHeights[x][z] = -1;
                    continue;
                }

                Biome biome = world.getBiome(
                        worldX,
                        surface.getY(),
                        worldZ
                );

                if (OceanBiomeRegistry.isOcean(biome)) {
                    heights[x][z] = surface.getY();
                    surfaceHeights[x][z] = surface.getY();
                    bridgeHeights[x][z] = -1;

                    costs[x][z] = 1000.0;
                    walkable[x][z] = false;

                    continue;
                }

                if (isWater(surface.getType())) {
                    int waterY = surface.getY();

                    bridgeCells[x][z] = true;
                    walkable[x][z] = true;

                    bridgeHeights[x][z] = waterY + 1;
                    heights[x][z] = waterY + 1;
                    surfaceHeights[x][z] = waterY;

                    costs[x][z] = 8.0;

                    continue;
                }

                Material material = surface.getType();
                int surfaceY = surface.getY();

                surfaceHeights[x][z] = surfaceY;
                heights[x][z] = surfaceY;
                bridgeHeights[x][z] = -1;

                Block above = surface.getRelative(0, 1, 0);
                Block aboveTwo = surface.getRelative(0, 2, 0);

                walkable[x][z] =
                        isNaturalSurface(material)
                                && isClearable(above)
                                && isClearable(aboveTwo);

                costs[x][z] = surfaceCost(material);
            }
        }
    }

    public boolean isWalkable(int x, int z) {
        return inside(x, z) && walkable[x][z];
    }

    public boolean isBridgeCell(int x, int z) {
        return inside(x, z) && bridgeCells[x][z];
    }

    public int heightAt(int x, int z) {
        return heights[x][z];
    }

    public int surfaceYAt(int x, int z) {
        return surfaceHeights[x][z];
    }

    public int bridgeYAt(int x, int z) {
        return bridgeHeights[x][z];
    }

    public double costAt(int x, int z) {
        return costs[x][z];
    }

    public double movementCost(
            int fromX,
            int fromZ,
            int toX,
            int toZ
    ) {
        double terrainCost =
                (costAt(fromX, fromZ) + costAt(toX, toZ)) / 2.0;

        int heightDifference = Math.abs(
                heightAt(fromX, fromZ) - heightAt(toX, toZ)
        );

        return terrainCost + heightDifference * 2.5;
    }

    public int worldX(int localX) {
        return chunkX + localX;
    }

    public int worldZ(int localZ) {
        return chunkZ + localZ;
    }

    private static Block findTopSurface(
            World world,
            int x,
            int z
    ) {
        for (int y = world.getMaxHeight() - 1;
             y >= world.getMinHeight();
             y--) {

            Block block = world.getBlockAt(x, y, z);
            Material material = block.getType();

            if (isWater(material)) {
                return block;
            }

            if (isLeaves(material)
                    || isRemovableCover(material)
                    || block.isPassable()) {
                continue;
            }

            return block;
        }

        return null;
    }

    private static boolean isWater(Material material) {
        return material == Material.WATER
                || material == Material.BUBBLE_COLUMN;
    }

    private static boolean isClearable(Block block) {
        return block.isPassable()
                || isLeaves(block.getType());
    }

    public static boolean isLeaves(Material material) {
        return material.name().endsWith("_LEAVES");
    }

    private static boolean isRemovableCover(Material material) {
        return switch (material.name()) {
            case "SHORT_GRASS",
                 "TALL_GRASS",
                 "GRASS",
                 "FERN",
                 "LARGE_FERN",
                 "DEAD_BUSH",
                 "SNOW" -> true;

            default -> false;
        };
    }

    private static boolean isNaturalSurface(Material material) {
        return switch (material) {
            case GRASS_BLOCK,
                 PACKED_MUD,
                 DIRT,
                 COARSE_DIRT,
                 ROOTED_DIRT,
                 PODZOL,
                 MYCELIUM,
                 MOSS_BLOCK,
                 SAND,
                 RED_SAND,
                 GRAVEL,
                 STONE,
                 ANDESITE,
                 GRANITE,
                 DIORITE,
                 TUFF,
                 CALCITE,
                 DEEPSLATE,
                 CLAY,
                 SNOW_BLOCK,
                 ICE,
                 PACKED_ICE,
                 BLUE_ICE -> true;

            default -> false;
        };
    }

    private static double surfaceCost(Material material) {
        return switch (material) {
            case GRASS_BLOCK,
                 DIRT,
                 COARSE_DIRT,
                 ROOTED_DIRT -> 1.0;

            case PODZOL,
                 MYCELIUM,
                 MOSS_BLOCK,
                 PACKED_MUD -> 1.2;

            case SAND,
                 RED_SAND -> 1.5;

            case GRAVEL -> 1.7;

            case STONE,
                 ANDESITE,
                 GRANITE,
                 DIORITE -> 2.0;

            case TUFF,
                 CALCITE,
                 DEEPSLATE -> 2.2;

            case CLAY -> 1.4;

            case SNOW_BLOCK,
                 ICE -> 1.8;

            case PACKED_ICE,
                 BLUE_ICE -> 2.0;

            default -> 1000.0;
        };
    }

    private boolean inside(int x, int z) {
        return x >= 0 && x < SIZE
                && z >= 0 && z < SIZE;
    }
}
