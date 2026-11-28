package me.giuca002.roads;

public record VillageCandidate(
        int chunkX,
        int chunkZ,
        int blockX,
        int blockZ,
        int regionX,
        int regionZ
) {
    public long distanceSquared(VillageCandidate other) {
        long dx = (long) blockX - other.blockX;
        long dz = (long) blockZ - other.blockZ;

        return dx * dx + dz * dz;
    }
}