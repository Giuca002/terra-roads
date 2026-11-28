
package me.giuca002.roads;

import org.bukkit.NamespacedKey;
import org.bukkit.block.Biome;

import java.util.Locale;
import java.util.Set;

public final class OceanBiomeRegistry {

    private OceanBiomeRegistry() {
    }

    // There's prob a better way to do this but this was the easiest way I found lol
    private static final Set<String> TERRA_OCEAN_BIOMES = Set.of(
            "COLD_ISLAND_SHALLOWS",
            "COLD_OCEAN",
            "COLD_OCEAN_OVERHANGS",
            "COLD_OCEAN_SLOPES",
            "COLD_DEEP_DEPTHS",
            "COLD_DEEP_OCEAN",
            "COLD_DEEP_DEPTHS_TRENCH",
            "COLD_DEEP_OCEAN_VENTS",
            "COLD_OCEAN_TRENCH",

            "FROZEN_DEEP_DEPTHS",
            "FROZEN_DEEP_OCEAN",
            "FROZEN_ISLAND_SHALLOWS",
            "FROZEN_OCEAN",
            "FROZEN_OCEAN_OVERHANGS",
            "FROZEN_OCEAN_SLOPES",
            "ICEBERG_OCEAN",
            "FROZEN_DEEP_DEPTHS_TRENCH",
            "FROZEN_DEEP_OCEAN_VENTS",
            "FROZEN_OCEAN_TRENCH",

            "KELP_FOREST",

            "SUBTROPICAL_DEEP_DEPTHS",
            "SUBTROPICAL_DEEP_OCEAN",
            "SUBTROPICAL_ISLAND_SHALLOWS",
            "SUBTROPICAL_OCEAN",
            "SUBTROPICAL_OCEAN_OVERHANGS",
            "SUBTROPICAL_OCEAN_SLOPES",
            "SUBTROPICAL_DEEP_DEPTHS_TRENCH",
            "SUBTROPICAL_DEEP_OCEAN_VENTS",
            "SUBTROPICAL_OCEAN_TRENCH",

            "SEAGRASS_MEADOW",

            "DEEP_DEPTHS",
            "DEEP_OCEAN",
            "ISLAND_SHALLOWS",
            "KELP_FOREST_GRAVEL",
            "OCEAN",
            "OCEAN_OVERHANGS",
            "OCEAN_SLOPES",
            "ROCKY_SHALLOW_OCEAN",
            "DEEP_DEPTHS_TRENCH",
            "DEEP_OCEAN_VENTS",
            "OCEAN_TRENCH",

            "CORAL_OCEAN",
            "CORAL_OCEAN_OVERHANGS",
            "CORAL_OCEAN_SLOPES",
            "SHALLOW_CORAL_OCEAN",
            "TROPICAL_DEEP_DEPTHS",
            "TROPICAL_DEEP_OCEAN",
            "CORAL_OCEAN_TRENCH",
            "TROPICAL_DEEP_DEPTHS_TRENCH",
            "TROPICAL_DEEP_OCEAN_VENTS",
            "TROPICAL_OCEAN_TRENCH",
            "TROPICAL_ISLAND_SHALLOWS",
            "TROPICAL_OCEAN",
            "TROPICAL_OCEAN_OVERHANGS",
            "TROPICAL_OCEAN_SLOPES"
    );

    public static boolean isOcean(Biome biome) {
        if (biome == null) {
            return false;
        }

        NamespacedKey key = biome.getKey();

        String namespace = key.getNamespace()
                .toLowerCase(Locale.ROOT);

        String path = key.getKey()
                .toUpperCase(Locale.ROOT);

        for (String id : TERRA_OCEAN_BIOMES) {
            if (path.equals(id)
                    || path.endsWith("/" + id)
                    || path.endsWith("_" + id)) {
                return true;
            }
        }

        return namespace.equals("minecraft")
                && path.contains("OCEAN");
    }
}
