package me.giuca002.roads;

import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class VillageNetworkPlanner {

    public static final int REGIONS_PER_SECTOR = 8;

    public static final int CHUNKS_PER_SECTOR =
            VillageCandidateGenerator.SPACING * REGIONS_PER_SECTOR;

    private static final Map<Long, List<GridPoint>> PATH_CACHE = new ConcurrentHashMap<>();

    private static final int MAX_NEW_PATHS_PER_REQUEST = 4;

    private VillageNetworkPlanner() {
    }

    public static List<RoadNetworkEdge> edgesNearChunk(
            World world,
            long seed,
            int chunkX,
            int chunkZ
    ) {
        int sectorX = Math.floorDiv(chunkX, CHUNKS_PER_SECTOR);
        int sectorZ = Math.floorDiv(chunkZ, CHUNKS_PER_SECTOR);

        List<RoadNetworkEdge> result = new ArrayList<>();
        int newPaths = 0;

        for (int x = sectorX - 1; x <= sectorX + 1; x++) {
            for (int z = sectorZ - 1; z <= sectorZ + 1; z++) {
                newPaths += collectEdgesForSector(
                        world, seed, x, z, chunkX, chunkZ, result, newPaths
                );
            }
        }

        return result;
    }

    private static int collectEdgesForSector(
            World world,
            long seed,
            int sectorX,
            int sectorZ,
            int targetChunkX,
            int targetChunkZ,
            List<RoadNetworkEdge> out,
            int alreadyGenerated
    ) {
        List<VillageCandidate> villages = getVillages(seed, sectorX, sectorZ);
        List<RoadNetworkEdge> abstractEdges = minimumSpanningTree(villages);

        VillageCandidate representative =
                getRepresentative(villages, sectorX, sectorZ);

        VillageCandidate east = getRepresentative(
                getVillages(seed, sectorX + 1, sectorZ),
                sectorX + 1,
                sectorZ
        );

        VillageCandidate south = getRepresentative(
                getVillages(seed, sectorX, sectorZ + 1),
                sectorX,
                sectorZ + 1
        );

        abstractEdges.add(new RoadNetworkEdge(representative, east, List.of()));
        abstractEdges.add(new RoadNetworkEdge(representative, south, List.of()));

        int generated = 0;

        for (RoadNetworkEdge abstractEdge : abstractEdges) {
            if (!edgeBoundingBoxIntersectsChunk(
                    abstractEdge.start(), abstractEdge.end(),
                    targetChunkX, targetChunkZ, 2
            )) {
                continue;
            }

            long cacheKey = edgeCacheKey(seed, abstractEdge.start(), abstractEdge.end());
            List<GridPoint> path = PATH_CACHE.get(cacheKey);

            if (path == null) {
                if (alreadyGenerated + generated >= MAX_NEW_PATHS_PER_REQUEST) {
                    // Budget exhausted — skip for now; another chunk load will retry.
                    continue;
                }
                path = RoadPathGenerator.generate(
                        world,
                        abstractEdge.start(),
                        abstractEdge.end()
                );
                PATH_CACHE.put(cacheKey, path);
                generated++;
            }

            out.add(new RoadNetworkEdge(
                    abstractEdge.start(),
                    abstractEdge.end(),
                    path
            ));
        }

        return generated;
    }

    public static List<RoadNetworkEdge> edgesForSector(
            World world,
            long seed,
            int sectorX,
            int sectorZ
    ) {
        List<VillageCandidate> villages = getVillages(seed, sectorX, sectorZ);
        List<RoadNetworkEdge> abstractEdges = minimumSpanningTree(villages);

        VillageCandidate representative =
                getRepresentative(villages, sectorX, sectorZ);

        VillageCandidate east = getRepresentative(
                getVillages(seed, sectorX + 1, sectorZ),
                sectorX + 1,
                sectorZ
        );

        VillageCandidate south = getRepresentative(
                getVillages(seed, sectorX, sectorZ + 1),
                sectorX,
                sectorZ + 1
        );

        abstractEdges.add(new RoadNetworkEdge(representative, east, List.of()));
        abstractEdges.add(new RoadNetworkEdge(representative, south, List.of()));

        List<RoadNetworkEdge> result = new ArrayList<>(abstractEdges.size());
        for (RoadNetworkEdge abstractEdge : abstractEdges) {
            long cacheKey = edgeCacheKey(seed, abstractEdge.start(), abstractEdge.end());
            List<GridPoint> path = PATH_CACHE.computeIfAbsent(cacheKey, k ->
                    RoadPathGenerator.generate(
                            world,
                            abstractEdge.start(),
                            abstractEdge.end()
                    )
            );
            result.add(new RoadNetworkEdge(
                    abstractEdge.start(),
                    abstractEdge.end(),
                    path
            ));
        }
        return result;
    }

    private static boolean edgeBoundingBoxIntersectsChunk(
            VillageCandidate a,
            VillageCandidate b,
            int chunkX,
            int chunkZ,
            int marginChunks
    ) {
        int minCX = Math.min(a.chunkX(), b.chunkX()) - marginChunks;
        int maxCX = Math.max(a.chunkX(), b.chunkX()) + marginChunks;
        int minCZ = Math.min(a.chunkZ(), b.chunkZ()) - marginChunks;
        int maxCZ = Math.max(a.chunkZ(), b.chunkZ()) + marginChunks;
        return chunkX >= minCX && chunkX <= maxCX
                && chunkZ >= minCZ && chunkZ <= maxCZ;
    }

    private static long edgeCacheKey(long seed, VillageCandidate a, VillageCandidate b) {
        int r1x = a.regionX();
        int r1z = a.regionZ();
        int r2x = b.regionX();
        int r2z = b.regionZ();

        // Order pairs so the key is commutative
        if (r1x > r2x || (r1x == r2x && r1z > r2z)) {
            int tx = r1x; r1x = r2x; r2x = tx;
            int tz = r1z; r1z = r2z; r2z = tz;
        }

        long h = seed;
        h = h * 31 + r1x;
        h = h * 31 + r1z;
        h = h * 31 + r2x;
        h = h * 31 + r2z;
        return h;
    }

    private static List<VillageCandidate> getVillages(
            long seed,
            int sectorX,
            int sectorZ
    ) {
        List<VillageCandidate> villages = new ArrayList<>(64);

        int firstRegionX = sectorX * REGIONS_PER_SECTOR;
        int firstRegionZ = sectorZ * REGIONS_PER_SECTOR;

        for (int x = 0; x < REGIONS_PER_SECTOR; x++) {
            for (int z = 0; z < REGIONS_PER_SECTOR; z++) {
                villages.add(
                        VillageCandidateGenerator.atRegion(
                                seed,
                                firstRegionX + x,
                                firstRegionZ + z
                        )
                );
            }
        }

        return villages;
    }

    private static VillageCandidate getRepresentative(
            List<VillageCandidate> villages,
            int sectorX,
            int sectorZ
    ) {
        long sectorSize = (long) CHUNKS_PER_SECTOR * 16L;

        long centerX = (long) sectorX * sectorSize + sectorSize / 2;
        long centerZ = (long) sectorZ * sectorSize + sectorSize / 2;

        VillageCandidate best = null;
        long bestDistance = Long.MAX_VALUE;

        for (VillageCandidate village : villages) {
            long dx = village.blockX() - centerX;
            long dz = village.blockZ() - centerZ;
            long distance = dx * dx + dz * dz;

            if (distance < bestDistance) {
                bestDistance = distance;
                best = village;
            }
        }

        return best;
    }

    private static List<RoadNetworkEdge> minimumSpanningTree(
            List<VillageCandidate> villages
    ) {
        int count = villages.size();
        List<RoadNetworkEdge> edges = new ArrayList<>(count - 1);

        boolean[] included = new boolean[count];
        long[] bestDistance = new long[count];
        int[] parent = new int[count];

        for (int i = 0; i < count; i++) {
            bestDistance[i] = Long.MAX_VALUE;
            parent[i] = -1;
        }

        bestDistance[0] = 0;

        for (int step = 0; step < count; step++) {
            int current = -1;
            long smallest = Long.MAX_VALUE;

            for (int i = 0; i < count; i++) {
                if (!included[i] && bestDistance[i] < smallest) {
                    smallest = bestDistance[i];
                    current = i;
                }
            }

            if (current < 0) {
                break;
            }

            included[current] = true;

            if (parent[current] >= 0) {
                edges.add(new RoadNetworkEdge(
                        villages.get(parent[current]),
                        villages.get(current),
                        List.of()
                ));
            }

            VillageCandidate from = villages.get(current);
            for (int i = 0; i < count; i++) {
                if (included[i]) {
                    continue;
                }
                long dist = from.distanceSquared(villages.get(i));
                if (dist < bestDistance[i]) {
                    bestDistance[i] = dist;
                    parent[i] = current;
                }
            }
        }

        return edges;
    }
}
