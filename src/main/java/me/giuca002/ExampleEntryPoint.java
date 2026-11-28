
package me.giuca002;

import com.dfsek.terra.addons.manifest.api.AddonInitializer;
import com.dfsek.terra.api.inject.annotations.Inject;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;
import me.giuca002.roads.VillageRoadManager;

public class ExampleEntryPoint implements AddonInitializer {

    @Inject
    private Logger logger;

    @Override
    public void initialize() {
        logger.info("Starting Terra Roads...");

        Plugin terraPlugin =
                Bukkit.getPluginManager().getPlugin("Terra");

        if (terraPlugin == null || !terraPlugin.isEnabled()) {
            logger.error("Could not find the enabled Terra Bukkit plugin.");
            return;
        }

        VillageRoadManager manager =
                new VillageRoadManager(terraPlugin, logger);

        Bukkit.getPluginManager().registerEvents(
                manager,
                terraPlugin
        );

        for (World world : Bukkit.getWorlds()) {
            for (Chunk chunk : world.getLoadedChunks()) {
                Bukkit.getScheduler().runTask(
                        terraPlugin,
                        () -> manager.onChunkLoaded(chunk)
                );
            }
        }

        logger.info("Terra Roads initialized successfully.");
    }
}
