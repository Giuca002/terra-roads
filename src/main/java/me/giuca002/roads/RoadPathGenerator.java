package me.giuca002.roads;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

public final class RoadPathGenerator {

    private static final int CORRIDOR_WIDTH = 36;

    private static final int WATER_SAMPLE_STEP = 8;

    private static final int LAND_GRID_STEP = 4;

    private static final int MAX_HEIGHT_STEP = 3;

    private static final int MAX_ASTAR_ITERATIONS = 2500;


    private static final double LINE_PULL = 0.035;

    private static final double WANDER_STRENGTH = 0.55;

    private RoadPathGenerator() {
    }

    public static List<GridPoint> generate(
            World world,
            VillageCandidate start,
            VillageCandidate end
    ) {
        int x0 = start.blockX();
        int z0 = start.blockZ();
        int x1 = end.blockX();
        int z1 = end.blockZ();

        if (x0 == x1 && z0 == z1) {
            return List.of(new GridPoint(x0, z0));
        }

        Map<Long, Sample> sampleCache = new HashMap<>();

        List<Segment> segments = detectSegments(world, x0, z0, x1, z1, sampleCache);

        List<GridPoint> fullPath = new ArrayList<>();
        GridPoint previousEnd = new GridPoint(x0, z0);
        fullPath.add(previousEnd);

        for (Segment seg : segments) {
            if (seg.type == SegmentType.WATER) {
                List<GridPoint> bridge = straightLine(seg.x0, seg.z0, seg.x1, seg.z1, 1);
                appendWithoutDuplicate(fullPath, bridge);
                previousEnd = new GridPoint(seg.x1, seg.z1);
            } else {
                List<GridPoint> landPath = findLandPath(
                        world,
                        previousEnd.x(), previousEnd.z(),
                        seg.x1, seg.z1,
                        x0, z0, x1, z1,
                        sampleCache
                );
                appendWithoutDuplicate(fullPath, landPath);
                if (!landPath.isEmpty()) {
                    previousEnd = landPath.get(landPath.size() - 1);
                }
            }
        }

        GridPoint finalPoint = new GridPoint(x1, z1);
        if (fullPath.isEmpty() || !fullPath.get(fullPath.size() - 1).equals(finalPoint)) {
            fullPath.add(finalPoint);
        }

        return densify(fullPath, 1);
    }

    private static List<Segment> detectSegments(
            World world, int x0, int z0, int x1, int z1,
            Map<Long, Sample> sampleCache
    ) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double length = Math.hypot(dx, dz);
        int samples = Math.max(2, (int) Math.ceil(length / WATER_SAMPLE_STEP) + 1);

        List<Sample> samplesList = new ArrayList<>(samples);
        for (int i = 0; i < samples; i++) {
            double t = (double) i / (samples - 1);
            int x = (int) Math.round(x0 + t * dx);
            int z = (int) Math.round(z0 + t * dz);
            samplesList.add(classify(world, x, z, sampleCache));
        }

        samplesList.set(0, classify(world, x0, z0, sampleCache));
        samplesList.set(samples - 1, classify(world, x1, z1, sampleCache));

        List<Segment> segments = new ArrayList<>();
        int i = 0;
        while (i < samplesList.size()) {
            boolean isWater = samplesList.get(i).type == SampleType.WATER;

            int j = i;
            while (j < samplesList.size()
                    && (samplesList.get(j).type == SampleType.WATER) == isWater) {
                j++;
            }

            Sample startS = samplesList.get(i);
            Sample endS = samplesList.get(j - 1);

            segments.add(new Segment(
                    isWater ? SegmentType.WATER : SegmentType.LAND,
                    startS.x, startS.z,
                    endS.x, endS.z
            ));

            i = j;
        }

        return segments;
    }

    private static List<GridPoint> findLandPath(
            World world,
            int startX, int startZ,
            int goalX, int goalZ,
            int idealX0, int idealZ0,
            int idealX1, int idealZ1,
            Map<Long, Sample> sampleCache
    ) {
        double dist = Math.hypot(goalX - startX, goalZ - startZ);
        if (dist < LAND_GRID_STEP * 1.5) {
            return straightLine(startX, startZ, goalX, goalZ, 1);
        }

        int minX = Math.min(startX, goalX) - CORRIDOR_WIDTH;
        int maxX = Math.max(startX, goalX) + CORRIDOR_WIDTH;
        int minZ = Math.min(startZ, goalZ) - CORRIDOR_WIDTH;
        int maxZ = Math.max(startZ, goalZ) + CORRIDOR_WIDTH;

        minX = Math.floorDiv(minX, LAND_GRID_STEP) * LAND_GRID_STEP;
        minZ = Math.floorDiv(minZ, LAND_GRID_STEP) * LAND_GRID_STEP;

        record Node(int x, int z, double f) {}

        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Map<Long, Double> gScore = new HashMap<>();
        Map<Long, Long> cameFrom = new HashMap<>();

        int gridStartX = Math.floorDiv(startX, LAND_GRID_STEP) * LAND_GRID_STEP;
        int gridStartZ = Math.floorDiv(startZ, LAND_GRID_STEP) * LAND_GRID_STEP;
        int gridGoalX = Math.floorDiv(goalX, LAND_GRID_STEP) * LAND_GRID_STEP;
        int gridGoalZ = Math.floorDiv(goalZ, LAND_GRID_STEP) * LAND_GRID_STEP;

        long startKey = key(gridStartX, gridStartZ);
        gScore.put(startKey, 0.0);
        open.add(new Node(gridStartX, gridStartZ,
                heuristic(gridStartX, gridStartZ, gridGoalX, gridGoalZ)));

        int[][] dirs = {
                {LAND_GRID_STEP, 0}, {-LAND_GRID_STEP, 0},
                {0, LAND_GRID_STEP}, {0, -LAND_GRID_STEP},
                {LAND_GRID_STEP, LAND_GRID_STEP}, {LAND_GRID_STEP, -LAND_GRID_STEP},
                {-LAND_GRID_STEP, LAND_GRID_STEP}, {-LAND_GRID_STEP, -LAND_GRID_STEP}
        };

        long goalKey = key(gridGoalX, gridGoalZ);
        int iterations = 0;
        long bestKey = startKey;
        double bestH = heuristic(gridStartX, gridStartZ, gridGoalX, gridGoalZ);

        while (!open.isEmpty() && iterations++ < MAX_ASTAR_ITERATIONS) {
            Node current = open.poll();
            long cKey = key(current.x, current.z);

            double hHere = heuristic(current.x, current.z, gridGoalX, gridGoalZ);
            if (hHere < bestH) {
                bestH = hHere;
                bestKey = cKey;
            }

            if (cKey == goalKey
                    || Math.hypot(current.x - gridGoalX, current.z - gridGoalZ) < LAND_GRID_STEP) {
                return reconstructPath(
                        cameFrom, cKey, startKey,
                        startX, startZ, goalX, goalZ
                );
            }

            double currentG = gScore.getOrDefault(cKey, Double.POSITIVE_INFINITY);
            Sample curSample = classify(world, current.x, current.z, sampleCache);

            for (int[] d : dirs) {
                int nx = current.x + d[0];
                int nz = current.z + d[1];

                if (nx < minX || nx > maxX || nz < minZ || nz > maxZ) {
                    continue;
                }

                Sample sample = classify(world, nx, nz, sampleCache);
                if (sample.type == SampleType.OCEAN || sample.type == SampleType.BLOCKED) {
                    continue;
                }

                if (curSample.surfaceY >= 0 && sample.surfaceY >= 0) {
                    if (Math.abs(sample.surfaceY - curSample.surfaceY) > MAX_HEIGHT_STEP) {
                        continue;
                    }
                }

                double lineDist = distanceToLine(nx, nz, idealX0, idealZ0, idealX1, idealZ1);
                double terrain = terrainCost(sample);
                double wander = wanderCost(nx, nz);
                double stepLen = Math.hypot(d[0], d[1]);
                double stepCost = stepLen * (terrain + wander + lineDist * LINE_PULL);

                double tentativeG = currentG + stepCost;
                long nKey = key(nx, nz);

                if (tentativeG < gScore.getOrDefault(nKey, Double.POSITIVE_INFINITY)) {
                    cameFrom.put(nKey, cKey);
                    gScore.put(nKey, tentativeG);
                    double f = tentativeG + heuristic(nx, nz, gridGoalX, gridGoalZ);
                    open.add(new Node(nx, nz, f));
                }
            }
        }

        if (bestKey != startKey && cameFrom.containsKey(bestKey)) {
            List<GridPoint> partial = reconstructPath(
                    cameFrom, bestKey, startKey,
                    startX, startZ, goalX, goalZ
            );
            if (!partial.isEmpty()) {
                GridPoint last = partial.get(partial.size() - 1);
                if (last.x() != goalX || last.z() != goalZ) {
                    appendWithoutDuplicate(partial, straightLine(last.x(), last.z(), goalX, goalZ, 1));
                }
            }
            return partial;
        }

        return straightLine(startX, startZ, goalX, goalZ, 1);
    }

    private static List<GridPoint> reconstructPath(
            Map<Long, Long> cameFrom,
            long endKey,
            long startKey,
            int realStartX, int realStartZ,
            int realGoalX, int realGoalZ
    ) {
        List<GridPoint> path = new ArrayList<>();
        long k = endKey;
        while (k != startKey && cameFrom.containsKey(k)) {
            path.add(new GridPoint(unkeyX(k), unkeyZ(k)));
            k = cameFrom.get(k);
        }
        path.add(new GridPoint(unkeyX(startKey), unkeyZ(startKey)));
        Collections.reverse(path);

        if (path.isEmpty() || path.get(0).x() != realStartX || path.get(0).z() != realStartZ) {
            path.add(0, new GridPoint(realStartX, realStartZ));
        }
        GridPoint last = path.get(path.size() - 1);
        if (last.x() != realGoalX || last.z() != realGoalZ) {
            path.add(new GridPoint(realGoalX, realGoalZ));
        }
        return path;
    }

    private static double terrainCost(Sample s) {
        return switch (s.type) {
            case LAND -> 1.0;
            case WATER -> 6.0;
            case OCEAN, BLOCKED -> 1000.0;
        };
    }

    private static double wanderCost(int x, int z) {
        double n1 = valueNoise(x * 0.03, z * 0.03);
        double n2 = valueNoise(x * 0.09 + 17.1, z * 0.09 - 9.3) * 0.4;
        return (n1 + n2) * WANDER_STRENGTH;
    }

    private static double valueNoise(double x, double z) {
        int x0 = (int) Math.floor(x);
        int z0 = (int) Math.floor(z);
        double fx = x - x0;
        double fz = z - z0;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);

        double v00 = hash01(x0, z0);
        double v10 = hash01(x0 + 1, z0);
        double v01 = hash01(x0, z0 + 1);
        double v11 = hash01(x0 + 1, z0 + 1);

        double a = v00 + (v10 - v00) * fx;
        double b = v01 + (v11 - v01) * fx;
        return a + (b - a) * fz;
    }

    private static double hash01(int x, int z) {
        long h = x * 374761393L + z * 668265263L;
        h = (h ^ (h >> 13)) * 1274126177L;
        h ^= (h >> 16);
        return (h & 0xffffff) / (double) 0xffffff;
    }

    private static double heuristic(int x, int z, int goalX, int goalZ) {
        return Math.hypot(goalX - x, goalZ - z);
    }

    private static double distanceToLine(
            int px, int pz,
            int x0, int z0, int x1, int z1
    ) {
        double dx = x1 - x0;
        double dz = z1 - z0;
        double lenSq = dx * dx + dz * dz;
        if (lenSq < 1e-6) {
            return Math.hypot(px - x0, pz - z0);
        }
        double t = ((px - x0) * dx + (pz - z0) * dz) / lenSq;
        t = Math.max(0, Math.min(1, t));
        double projX = x0 + t * dx;
        double projZ = z0 + t * dz;
        return Math.hypot(px - projX, pz - projZ);
    }

    private static List<GridPoint> straightLine(
            int x0, int z0, int x1, int z1, int step
    ) {
        List<GridPoint> points = new ArrayList<>();
        double dx = x1 - x0;
        double dz = z1 - z0;
        double len = Math.hypot(dx, dz);
        if (len < 1) {
            points.add(new GridPoint(x0, z0));
            return points;
        }

        int n = Math.max(1, (int) Math.ceil(len / Math.max(1, step)));
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n;
            int x = (int) Math.round(x0 + t * dx);
            int z = (int) Math.round(z0 + t * dz);
            points.add(new GridPoint(x, z));
        }
        return points;
    }

    private static void appendWithoutDuplicate(List<GridPoint> target, List<GridPoint> extra) {
        for (GridPoint p : extra) {
            if (target.isEmpty() || !target.get(target.size() - 1).equals(p)) {
                target.add(p);
            }
        }
    }

    private static List<GridPoint> densify(List<GridPoint> sparse, int maxGap) {
        if (sparse.size() < 2) {
            return sparse;
        }
        int gap = Math.max(1, maxGap);
        List<GridPoint> dense = new ArrayList<>();
        dense.add(sparse.get(0));

        for (int i = 1; i < sparse.size(); i++) {
            GridPoint prev = sparse.get(i - 1);
            GridPoint curr = sparse.get(i);
            double dist = prev.distance(curr);
            if (dist > gap) {
                int steps = (int) Math.ceil(dist / gap);
                for (int s = 1; s < steps; s++) {
                    double t = (double) s / steps;
                    int x = (int) Math.round(prev.x() + t * (curr.x() - prev.x()));
                    int z = (int) Math.round(prev.z() + t * (curr.z() - prev.z()));
                    GridPoint mid = new GridPoint(x, z);
                    if (!dense.get(dense.size() - 1).equals(mid)) {
                        dense.add(mid);
                    }
                }
            }
            if (!dense.get(dense.size() - 1).equals(curr)) {
                dense.add(curr);
            }
        }
        return dense;
    }

    private static Sample classify(
            World world, int x, int z, Map<Long, Sample> cache
    ) {
        long k = key(x, z);
        Sample cached = cache.get(k);
        if (cached != null) {
            return cached;
        }
        Sample result = classifyUncached(world, x, z);
        cache.put(k, result);
        return result;
    }

    private static Sample classifyUncached(World world, int x, int z) {
        int chunkX = x >> 4;
        int chunkZ = z >> 4;

        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            return new Sample(x, z, SampleType.LAND, -1);
        }

        int surfaceY;
        try {
            surfaceY = world.getHighestBlockYAt(x, z);
        } catch (Exception e) {
            return new Sample(x, z, SampleType.LAND, -1);
        }

        if (surfaceY < world.getMinHeight() || surfaceY >= world.getMaxHeight()) {
            return new Sample(x, z, SampleType.BLOCKED, -1);
        }

        Block surface = world.getBlockAt(x, surfaceY, z);
        Material type = surface.getType();

        int minY = world.getMinHeight();
        for (int guard = 0; guard < 8 && surfaceY > minY; guard++) {
            if (isLeaves(type) || isRemovableCover(type) || surface.isPassable()) {
                surfaceY--;
                surface = world.getBlockAt(x, surfaceY, z);
                type = surface.getType();
            } else {
                break;
            }
        }

        Biome biome = world.getBiome(x, surfaceY, z);
        if (OceanBiomeRegistry.isOcean(biome)) {
            return new Sample(x, z, SampleType.OCEAN, surfaceY);
        }

        if (isWater(type)) {
            return new Sample(x, z, SampleType.WATER, surfaceY);
        }

        return new Sample(x, z, SampleType.LAND, surfaceY);
    }

    private static boolean isWater(Material material) {
        return material == Material.WATER || material == Material.BUBBLE_COLUMN;
    }

    private static boolean isLeaves(Material material) {
        return material.name().endsWith("_LEAVES");
    }

    private static boolean isRemovableCover(Material material) {
        return switch (material.name()) {
            case "SHORT_GRASS", "TALL_GRASS", "GRASS", "FERN",
                 "LARGE_FERN", "DEAD_BUSH", "SNOW" -> true;
            default -> false;
        };
    }

    private static long key(int x, int z) {
        return ((long) x << 32) | (z & 0xffffffffL);
    }

    private static int unkeyX(long k) {
        return (int) (k >> 32);
    }

    private static int unkeyZ(long k) {
        return (int) k;
    }

    private enum SampleType { LAND, WATER, OCEAN, BLOCKED }

    private enum SegmentType { LAND, WATER }

    private record Sample(int x, int z, SampleType type, int surfaceY) {}

    private record Segment(SegmentType type, int x0, int z0, int x1, int z1) {}
}
