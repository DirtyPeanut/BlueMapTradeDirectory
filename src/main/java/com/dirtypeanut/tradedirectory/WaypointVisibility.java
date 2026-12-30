package com.dirtypeanut.tradedirectory;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** JourneyMap persists hidden IDs, but has no separate record of an explicit opt-in. */
public final class WaypointVisibility implements Listener {
    private final Plugin owner;
    private final Path directory;

    public WaypointVisibility(Plugin owner) {
        this.owner = owner;
        directory = owner.getDataFolder().toPath().resolve("waypoint-visibility");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void join(PlayerJoinEvent event) {
        if (!owner.getConfig().getBoolean("journey-map.enabled", false)) return;
        var plugin = owner.getServer().getPluginManager().getPlugin("journeymap");
        if (plugin == null || !plugin.isEnabled()) return;
        try {
            initialize(new JourneyMapAdapter(plugin,owner.getConfig().getString("storage-namespace",Identity.ID)), event.getPlayer().getUniqueId(), visibleByDefault());
        } catch (Exception | LinkageError ex) {
            owner.getLogger().warning("JourneyMap waypoint defaults unavailable: " + ex);
        }
    }

    private boolean visibleByDefault() {
        return owner.getConfig().getBoolean("journey-map.visible-by-default", false);
    }

    private static Set<String> ids(JourneyMapAdapter store) throws Exception {
        var ids = new HashSet<String>();
        for (var entry : store.owned()) ids.add(entry.guid());
        return ids;
    }

    public void initialize(JourneyMapAdapter store, UUID playerId, boolean visible) throws Exception {
        initialize(directory, playerId, ids(store), visible, unseen -> store.hideForPlayer(playerId, unseen));
    }

    public void online(JourneyMapAdapter store) throws Exception {
        var players = owner.getServer().getOnlinePlayers();
        if (players.isEmpty()) return;
        var current = ids(store);
        for (var player : players) {
            var id = player.getUniqueId();
            initialize(directory, id, current, visibleByDefault(), unseen -> store.hideForPlayer(id, unseen));
        }
    }

    interface Hide { void apply(Collection<String> ids) throws Exception; }

    static void initialize(Path directory, UUID playerId, Set<String> current, boolean visible, Hide hide)
            throws Exception {
        var file = directory.resolve(playerId + ".txt");
        Set<String> seen = Files.notExists(file) ? Set.of() : new HashSet<>(Files.readAllLines(file));
        if (seen.equals(current)) return;
        var unseen = new HashSet<>(current);
        unseen.removeAll(seen);
        Files.createDirectories(directory);
        var temp = Files.createTempFile(directory, "seen-", ".tmp");
        try {
            Files.write(temp, current);
            if (!visible && !unseen.isEmpty()) hide.apply(unseen);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
