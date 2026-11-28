package me.giuca002.roads;

import java.util.Random;

public final class VillageCandidateGenerator {

    public static final int SPACING = 34;
    public static final int SEPARATION = 8;
    public static final int SALT = 10387312;

    private static final int RANGE = SPACING - SEPARATION;

    private VillageCandidateGenerator() {
    }

    public static VillageCandidate atRegion(
            long worldSeed,
            int regionX,
            int regionZ
    ) {

        Random random = new Random(worldSeed);

        long seedX = random.nextLong();
        long seedZ = random.nextLong();

        long regionSeed =
                (long) regionX * seedX
                        ^ (long) regionZ * seedZ
                        ^ worldSeed
                        ^ SALT;

        random.setSeed(regionSeed);

        int offsetX = random.nextInt(RANGE);
        int offsetZ = random.nextInt(RANGE);

        int chunkX = regionX * SPACING + offsetX;
        int chunkZ = regionZ * SPACING + offsetZ;

        return new VillageCandidate(
                chunkX,
                chunkZ,
                chunkX * 16 + 8,
                chunkZ * 16 + 8,
                regionX,
                regionZ
        );
    }

    public static VillageCandidate forChunk(
            long worldSeed,
            int chunkX,
            int chunkZ
    ) {
        int regionX = Math.floorDiv(chunkX, SPACING);
        int regionZ = Math.floorDiv(chunkZ, SPACING);

        return atRegion(worldSeed, regionX, regionZ);
    }
}