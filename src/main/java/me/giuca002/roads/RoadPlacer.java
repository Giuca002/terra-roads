package me.giuca002.roads;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Fence;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class RoadPlacer {

    private static final int DECOR_INTERVAL = 14;

    private RoadPlacer() {
    }

    public static void placeEdgeInChunk(
            World world,
            Chunk chunk,
            RoadNetworkEdge edge
    ) {
        List<GridPoint> path = edge.path();
        if (path == null || path.size() < 2) {
            return;
        }

        int minX = chunk.getX() * 16;
        int minZ = chunk.getZ() * 16;
        int maxX = minX + 15;
        int maxZ = minZ + 15;

        List<GridPoint> relevant = new java.util.ArrayList<>();

        for (int i = 0; i < path.size(); i++) {
            GridPoint p = path.get(i);
            boolean inside = p.x() >= minX && p.x() <= maxX
                    && p.z() >= minZ && p.z() <= maxZ;

            if (inside) {
                if (relevant.isEmpty() && i > 0) {
                    relevant.add(path.get(i - 1));
                }
                relevant.add(p);
            } else if (!relevant.isEmpty()) {
                relevant.add(p);
            }
        }

        if (relevant.size() < 2) {
            for (int i = 0; i < path.size() - 1; i++) {
                GridPoint a = path.get(i);
                GridPoint b = path.get(i + 1);
                if (segmentTouchesChunk(a.x(), a.z(), b.x(), b.z(), minX, minZ, maxX, maxZ)) {
                    relevant.add(a);
                    relevant.add(b);
                }
            }
        }

        if (relevant.size() < 2) {
            return;
        }

        placeWidePath(world, relevant, minX, minZ, maxX, maxZ);
    }

    private static boolean segmentTouchesChunk(
            int x0, int z0, int x1, int z1,
            int minX, int minZ, int maxX, int maxZ
    ) {
        int sMinX = Math.min(x0, x1);
        int sMaxX = Math.max(x0, x1);
        int sMinZ = Math.min(z0, z1);
        int sMaxZ = Math.max(z0, z1);
        return sMaxX >= minX && sMinX <= maxX && sMaxZ >= minZ && sMinZ <= maxZ;
    }

    private static void placeWidePath(
            World world,
            List<GridPoint> path,
            int minX,
            int minZ,
            int maxX,
            int maxZ
    ) {
        Set<Long> placed = new HashSet<>();
        int centerlineIndex = 0;

        for (int i = 0; i < path.size() - 1; i++) {
            GridPoint a = path.get(i);
            GridPoint b = path.get(i + 1);

            int tangentX = b.x() - a.x();
            int tangentZ = b.z() - a.z();

            int perpendicularX;
            int perpendicularZ;
            if (Math.abs(tangentX) >= Math.abs(tangentZ)) {
                perpendicularX = 0;
                perpendicularZ = 1;
            } else {
                perpendicularX = 1;
                perpendicularZ = 0;
            }

            for (int[] cell : bresenham(a.x(), a.z(), b.x(), b.z())) {
                int cx = cell[0];
                int cz = cell[1];

                if (i < path.size() - 2 && cx == b.x() && cz == b.z()) {
                    continue;
                }

                boolean isLandPath = false;

                for (int width = -1; width <= 2; width++) {
                    int wx = cx + perpendicularX * width;
                    int wz = cz + perpendicularZ * width;

                    if (wx < minX || wx > maxX || wz < minZ || wz > maxZ) {
                        continue;
                    }

                    long key = ((long) wx << 32) | (wz & 0xffffffffL);
                    if (!placed.add(key)) {
                        continue;
                    }

                    if (placeCell(world, wx, wz)) {
                        isLandPath = true;
                    }
                }

                if (isLandPath && centerlineIndex % DECOR_INTERVAL == 0) {
                    tryPlaceDecoration(
                            world, cx, cz,
                            perpendicularX, perpendicularZ,
                            minX, minZ, maxX, maxZ
                    );
                }
                centerlineIndex++;
            }
        }
    }

    private static boolean placeCell(World world, int x, int z) {
        Block surface = findSurface(world, x, z);
        if (surface == null) {
            return false;
        }

        Material type = surface.getType();

        if (OceanBiomeRegistry.isOcean(world.getBiome(x, surface.getY(), z))) {
            return false;
        }

        if (isWater(type)) {
            placeBridgeBlock(world, x, z, surface.getY() + 1);
            return false;
        }

        Block above = surface.getRelative(0, 1, 0);
        Block aboveTwo = surface.getRelative(0, 2, 0);

        clearPathVegetation(above);
        clearPathVegetation(aboveTwo);

        if (isPathVegetation(type)) {
            Block below = surface.getRelative(0, -1, 0);
            if (isNaturalSurface(below.getType())) {
                surface = below;
                type = surface.getType();
                above = surface.getRelative(0, 1, 0);
                aboveTwo = surface.getRelative(0, 2, 0);
                clearPathVegetation(above);
                clearPathVegetation(aboveTwo);
            }
        }

        if (isBlocked(above) || isBlocked(aboveTwo)) {
            return false;
        }

        if (isNaturalSurface(type)) {
            int hash = Math.floorMod(x * 734287 + z * 19349663, 100);
            if (hash < 75) {
                surface.setType(Material.DIRT_PATH, false);
            }
            clearPathVegetation(surface.getRelative(0, 1, 0));
            clearPathVegetation(surface.getRelative(0, 2, 0));
            return true;
        }
        return false;
    }

    private static void clearPathVegetation(Block block) {
        if (block == null) {
            return;
        }
        Material m = block.getType();
        if (isPathVegetation(m)) {
            if (m == Material.TALL_GRASS || m == Material.LARGE_FERN
                    || m.name().contains("TALL_") || isDoublePlant(m)) {
                Block below = block.getRelative(0, -1, 0);
                Block above = block.getRelative(0, 1, 0);
                if (isPathVegetation(below.getType())) {
                    below.setType(Material.AIR, false);
                }
                if (isPathVegetation(above.getType())) {
                    above.setType(Material.AIR, false);
                }
            }
            block.setType(Material.AIR, false);
        }
    }

    private static boolean isPathVegetation(Material material) {
        String name = material.name();
        return switch (name) {
            case "SHORT_GRASS", "TALL_GRASS", "GRASS", "FERN", "LARGE_FERN",
                 "DEAD_BUSH", "SNOW", "MOSS_CARPET", "PINK_PETALS",
                 "LEAF_LITTER", "WILDFLOWERS",
                 "DANDELION", "POPPY", "BLUE_ORCHID", "ALLIUM",
                 "AZURE_BLUET", "RED_TULIP", "ORANGE_TULIP", "WHITE_TULIP",
                 "PINK_TULIP", "OXEYE_DAISY", "CORNFLOWER", "LILY_OF_THE_VALLEY",
                 "TORCHFLOWER", "WITHER_ROSE", "SUNFLOWER", "LILAC",
                 "ROSE_BUSH", "PEONY", "PITCHER_PLANT",
                 "SWEET_BERRY_BUSH", "AZALEA", "FLOWERING_AZALEA",
                 "BROWN_MUSHROOM", "RED_MUSHROOM",
                 "CRIMSON_ROOTS", "WARPED_ROOTS", "NETHER_SPROUTS" -> true;
            default ->
                    name.endsWith("_SAPLING")
                            || name.contains("FLOWER")
                            || name.contains("PETAL")
                            || name.equals("HANGING_ROOTS");
        };
    }

    private static boolean isDoublePlant(Material material) {
        return switch (material.name()) {
            case "SUNFLOWER", "LILAC", "ROSE_BUSH", "PEONY",
                 "TALL_GRASS", "LARGE_FERN", "PITCHER_PLANT" -> true;
            default -> false;
        };
    }

    private static void tryPlaceDecoration(
            World world,
            int cx, int cz,
            int perpX, int perpZ,
            int minX, int minZ, int maxX, int maxZ
    ) {
        int hash = Math.floorMod(cx * 31 + cz * 17, 100);
        if (hash < 25) {
            return;
        }

        int side = (hash % 2 == 0) ? 1 : -1;
        int edgeOffset = side > 0 ? 3 : -2;
        int dx = cx + perpX * edgeOffset;
        int dz = cz + perpZ * edgeOffset;

        if (dx < minX || dx > maxX || dz < minZ || dz > maxZ) {
            edgeOffset = side > 0 ? -2 : 3;
            dx = cx + perpX * edgeOffset;
            dz = cz + perpZ * edgeOffset;
            if (dx < minX || dx > maxX || dz < minZ || dz > maxZ) {
                return;
            }
            side = -side;
        }

        Block surface = findSurface(world, dx, dz);
        if (surface == null) {
            return;
        }
        Material st = surface.getType();
        if (isWater(st) || OceanBiomeRegistry.isOcean(world.getBiome(dx, surface.getY(), dz))) {
            return;
        }
        if (!isNaturalSurface(st) && st != Material.DIRT_PATH) {
            return;
        }

        int baseY = surface.getY();
        for (int y = 1; y <= 5; y++) {
            Block b = world.getBlockAt(dx, baseY + y, dz);
            if (isBlocked(b) && !isPathVegetation(b.getType())) {
                return;
            }
            if (isPathVegetation(b.getType())) {
                b.setType(Material.AIR, false);
            }
        }

        int style = Math.floorMod(cx * 13 + cz * 7, 3);

        int inwardX = perpX * -Integer.signum(edgeOffset);
        int inwardZ = perpZ * -Integer.signum(edgeOffset);
        BlockFace armFacing = faceFromPerp(inwardX, inwardZ);

        switch (style) {
            case 0 -> placeHangingLanternPost(world, dx, baseY, dz, armFacing);
            case 1 -> placeShortLanternPost(world, dx, baseY, dz);
            default -> placeFenceSegment(world, dx, baseY, dz, perpX, perpZ, side);
        }
    }

    private static BlockFace faceFromPerp(int px, int pz) {
        if (Math.abs(px) >= Math.abs(pz)) {
            return px >= 0 ? BlockFace.EAST : BlockFace.WEST;
        }
        return pz >= 0 ? BlockFace.SOUTH : BlockFace.NORTH;
    }

    private static void placeHangingLanternPost(
            World world, int x, int baseY, int z, BlockFace armDir
    ) {
        int ax = x + armDir.getModX();
        int az = z + armDir.getModZ();

        forceSet(world, x, baseY + 1, z, Material.ANDESITE_WALL);
        forceSet(world, x, baseY + 2, z, Material.OAK_FENCE);
        forceSet(world, x, baseY + 3, z, Material.OAK_FENCE);
        forceSet(world, x, baseY + 4, z, Material.OAK_FENCE);
        forceSet(world, x, baseY + 5, z, Material.OAK_FENCE);
        forceSet(world, ax, baseY + 5, az, Material.OAK_FENCE);

        updateFenceConnections(world.getBlockAt(x, baseY + 5, z));
        updateFenceConnections(world.getBlockAt(ax, baseY + 5, az));

        forceChain(world, ax, baseY + 4, az);
        forceLantern(world, ax, baseY + 3, az, true);
    }

    private static void placeShortLanternPost(World world, int x, int baseY, int z) {
        forceSet(world, x, baseY + 1, z, Material.ANDESITE_WALL);
        forceSet(world, x, baseY + 2, z, Material.OAK_FENCE);
        forceLantern(world, x, baseY + 3, z, false);
    }

    private static void forceChain(World world, int x, int y, int z) {
        Block block = world.getBlockAt(x, y, z);
        for (String id : new String[]{
                "minecraft:chain[axis=y]",
                "minecraft:iron_chain[axis=y]",
                "chain[axis=y]",
                "iron_chain[axis=y]"
        }) {
            try {
                block.setBlockData(Bukkit.createBlockData(id), false);
                return;
            } catch (IllegalArgumentException ignored) {
            }
        }
        Material mat = Material.matchMaterial("CHAIN");
        if (mat == null) {
            mat = Material.matchMaterial("IRON_CHAIN");
        }
        if (mat != null) {
            block.setType(mat, false);
        }
    }

    private static void forceLantern(World world, int x, int y, int z, boolean hanging) {
        Block block = world.getBlockAt(x, y, z);
        String hangingState = hanging ? "true" : "false";
        for (String id : new String[]{
                "minecraft:lantern[hanging=" + hangingState + "]",
                "lantern[hanging=" + hangingState + "]",
                "minecraft:lantern",
                "lantern"
        }) {
            try {
                block.setBlockData(Bukkit.createBlockData(id), false);
                return;
            } catch (IllegalArgumentException ignored) {
            }
        }
        Material mat = Material.matchMaterial("LANTERN");
        if (mat != null) {
            block.setType(mat, false);
        }
    }

    private static void placeFenceSegment(
            World world, int x, int baseY, int z,
            int perpX, int perpZ, int side
    ) {
        int alongX = -perpZ;
        int alongZ = perpX;

        Block[] placed = new Block[3];

        for (int i = -1; i <= 1; i++) {
            int fx = x + alongX * i;
            int fz = z + alongZ * i;
            Block surface = findSurface(world, fx, fz);
            if (surface == null || isWater(surface.getType())) {
                continue;
            }
            int fy = surface.getY() + 1;
            forceSet(world, fx, fy, fz, Material.OAK_FENCE);
            placed[i + 1] = world.getBlockAt(fx, fy, fz);
        }

        for (Block fenceBlock : placed) {
            if (fenceBlock != null) {
                updateFenceConnections(fenceBlock);
            }
        }
    }

    private static void updateFenceConnections(Block block) {
        if (!(block.getBlockData() instanceof Fence fence)) {
            return;
        }
        for (BlockFace face : new BlockFace[]{
                BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
        }) {
            fence.setFace(face, canFenceConnectTo(block.getRelative(face)));
        }
        block.setBlockData(fence, false);
    }

    private static boolean canFenceConnectTo(Block neighbor) {
        String name = neighbor.getType().name();
        return name.endsWith("_FENCE") || name.endsWith("_WALL");
    }

    private static void forceSet(World world, int x, int y, int z, Material material) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
            return;
        }
        world.getBlockAt(x, y, z).setType(material, false);
    }

    private static boolean canReplace(Block block) {
        Material m = block.getType();
        return m.isAir() || isPathVegetation(m) || m == Material.SNOW
                || m == Material.MOSS_CARPET;
    }

    private static void placeBridgeBlock(World world, int x, int z, int bridgeY) {
        if (bridgeY < world.getMinHeight() || bridgeY >= world.getMaxHeight() - 2) {
            return;
        }

        Block deck = world.getBlockAt(x, bridgeY - 1, z);
        Block above = deck.getRelative(0, 1, 0);
        Block aboveTwo = deck.getRelative(0, 2, 0);

        if (isBlocked(above) || isBlocked(aboveTwo)) {
            return;
        }

        int pattern = Math.floorMod(x * 31 + z * 17, 100);
        Material deckMaterial = pattern < 60
                ? Material.OAK_PLANKS
                : Material.STRIPPED_OAK_WOOD;

        deck.setType(deckMaterial, false);
    }

    private static java.util.List<int[]> bresenham(int x0, int z0, int x1, int z1) {
        java.util.List<int[]> cells = new java.util.ArrayList<>();
        int dx = Math.abs(x1 - x0);
        int dz = Math.abs(z1 - z0);
        int sx = x0 < x1 ? 1 : -1;
        int sz = z0 < z1 ? 1 : -1;
        int err = dx - dz;

        int x = x0;
        int z = z0;
        while (true) {
            cells.add(new int[]{x, z});
            if (x == x1 && z == z1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 > -dz) {
                err -= dz;
                x += sx;
            }
            if (e2 < dx) {
                err += dx;
                z += sz;
            }
        }
        return cells;
    }

    private static Block findSurface(World world, int x, int z) {
        int surfaceY;
        try {
            surfaceY = world.getHighestBlockYAt(x, z);
        } catch (Exception e) {
            return null;
        }

        if (surfaceY < world.getMinHeight() || surfaceY >= world.getMaxHeight()) {
            return null;
        }

        Block surface = world.getBlockAt(x, surfaceY, z);
        Material material = surface.getType();
        int minY = world.getMinHeight();

        for (int guard = 0; guard < 12 && surfaceY > minY; guard++) {
            if (isWater(material)) {
                return surface;
            }
            if (isLeaves(material) || isRemovableCover(material) || isPathVegetation(material)
                    || surface.isPassable()) {
                surfaceY--;
                surface = world.getBlockAt(x, surfaceY, z);
                material = surface.getType();
                continue;
            }
            return surface;
        }

        if (isWater(material) || !surface.isPassable()) {
            return surface;
        }
        return null;
    }

    private static boolean isBlocked(Block block) {
        if (isLeaves(block.getType()) || isPathVegetation(block.getType())) {
            return false;
        }
        return !block.isPassable() && !block.isLiquid();
    }

    private static boolean isWater(Material material) {
        return material == Material.WATER || material == Material.BUBBLE_COLUMN;
    }

    private static boolean isLeaves(Material material) {
        return material.name().endsWith("_LEAVES");
    }

    private static boolean isRemovableCover(Material material) {
        return isPathVegetation(material);
    }

    private static boolean isNaturalSurface(Material material) {
        return switch (material) {
            case GRASS_BLOCK, PACKED_MUD, DIRT, COARSE_DIRT, ROOTED_DIRT,
                 PODZOL, MYCELIUM, MOSS_BLOCK, SAND, RED_SAND, GRAVEL,
                 STONE, ANDESITE, GRANITE, DIORITE, TUFF, CALCITE,
                 DEEPSLATE, CLAY, SNOW_BLOCK, ICE, PACKED_ICE, BLUE_ICE,
                 DIRT_PATH -> true;
            default -> false;
        };
    }
}