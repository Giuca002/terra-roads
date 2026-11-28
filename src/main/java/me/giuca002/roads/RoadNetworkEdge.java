package me.giuca002.roads;

import java.util.List;


public record RoadNetworkEdge(
        VillageCandidate start,
        VillageCandidate end,
        List<GridPoint> path
) {
    public long lengthSquared() {
        return start.distanceSquared(end);
    }


    public boolean intersectsChunk(int chunkX, int chunkZ) {
        if (path == null || path.isEmpty()) {
            return false;
        }

        int minBlockX = chunkX * 16;
        int minBlockZ = chunkZ * 16;
        int maxBlockX = minBlockX + 15;
        int maxBlockZ = minBlockZ + 15;

        // Quick reject using overall bounds
        int pathMinX = Integer.MAX_VALUE;
        int pathMaxX = Integer.MIN_VALUE;
        int pathMinZ = Integer.MAX_VALUE;
        int pathMaxZ = Integer.MIN_VALUE;

        for (GridPoint p : path) {
            pathMinX = Math.min(pathMinX, p.x());
            pathMaxX = Math.max(pathMaxX, p.x());
            pathMinZ = Math.min(pathMinZ, p.z());
            pathMaxZ = Math.max(pathMaxZ, p.z());
        }

        return pathMaxX >= minBlockX && pathMinX <= maxBlockX
                && pathMaxZ >= minBlockZ && pathMinZ <= maxBlockZ;
    }
}
