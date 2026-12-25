package dev.eterea.spawners.api;

import dev.eterea.spawners.EtereaSpawners;
import dev.eterea.spawners.SpawnerData;
import org.bukkit.Location;
import org.bukkit.plugin.java.JavaPlugin;

/** API pública simples (thread principal). */
public final class EtereaSpawnersAPI {
    private EtereaSpawnersAPI() {}

    private static EtereaSpawners plugin() {
        return JavaPlugin.getPlugin(EtereaSpawners.class);
    }

    /** Upgrades do spawner na localização, ou null se não houver registro. */
    public static SpawnerData dataAt(Location location) {
        return plugin().store().get(location.getWorld().getName(),
                location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    public static int levelAt(Location location, String upgrade) {
        SpawnerData data = dataAt(location);
        return data == null ? 0 : data.level(upgrade);
    }

    /** Efeito valendo agora (comprado E ligado). */
    public static boolean toggleAt(Location location, String toggle) {
        SpawnerData data = dataAt(location);
        return data != null && data.toggle(toggle);
    }

    /** Toggle comprado (posse), mesmo se estiver desligado. */
    public static boolean ownsToggleAt(Location location, String toggle) {
        SpawnerData data = dataAt(location);
        return data != null && data.owns(toggle);
    }
}
