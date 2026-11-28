package me.giuca002.roads;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class VillageRoadManager implements Listener {

    private final Plugin plugin;
    private final Logger logger;

    private final Set<ChunkKey> processedChunks =
            ConcurrentHashMap.newKeySet();

    public VillageRoadManager(Plugin plugin, Logger logger) {
        this.plugin = plugin;
        this.logger = logger;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChunkLoad(ChunkLoadEvent event) {
        Chunk chunk = event.getChunk();

        Bukkit.getScheduler().runTask(
                plugin,
                () -> onChunkLoaded(chunk)
        );
    }

    public void onChunkLoaded(Chunk chunk) {
        if (!chunk.isLoaded()) {
            return;
        }

        World world = chunk.getWorld();

        ChunkKey key = new ChunkKey(
                world.getUID(),
                chunk.getX(),
                chunk.getZ()
        );

        if (!processedChunks.add(key)) {
            return;
        }

        long seed = world.getSeed();

        List<RoadNetworkEdge> edges;
        try {
            edges = VillageNetworkPlanner.edgesNearChunk(
                    world,
                    seed,
                    chunk.getX(),
                    chunk.getZ()
            );
        } catch (Exception e) {

            processedChunks.remove(key);
            return;
        }

        int placed = 0;

        for (RoadNetworkEdge edge : edges) {
            if (edge.intersectsChunk(chunk.getX(), chunk.getZ())) {
                try {
                    RoadPlacer.placeEdgeInChunk(world, chunk, edge);
                    placed++;
                } catch (Exception e) {
                    logger.debug(
                            "Failed placing edge in chunk {}, {}: {}",
                            chunk.getX(), chunk.getZ(), e.toString()
                    );
                }
            }
        }
    }

    private record ChunkKey(
            UUID worldId,
            int x,
            int z
    ) {
    }
}
