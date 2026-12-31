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
import java.util.HashMap;
import java.util.Set;
import java.util.Map;
import java.util.UUID;

/** JourneyMap stores visibility. Track only which defaults a player has already received. */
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

    public void initialize(JourneyMapAdapter store, UUID playerId, boolean visible) throws Exception {
        initialize(directory, playerId, store.visibilityIds(), visible, (newIds, moved) -> store.hideForPlayer(playerId, newIds, moved));
    }

    public void online(JourneyMapAdapter store) throws Exception {
        var players = owner.getServer().getOnlinePlayers();
        if (players.isEmpty()) return;
        var current = store.visibilityIds();
        Exception failure = null;
        for (var player : players) {
            var id = player.getUniqueId();
            try {
                initialize(directory, id, current, visibleByDefault(), (newIds, moved) -> store.hideForPlayer(id, newIds, moved));
            } catch (Exception ex) {
                // A bad file for one player must not skip everyone later in the list.
                if (failure == null) failure = ex;
                else failure.addSuppressed(ex);
            }
        }
        if (failure != null) throw failure;
    }

    interface Hide { void apply(Collection<String> ids, Map<String,String> moved) throws Exception; }

    static void initialize(Path directory, UUID playerId, Map<String,String> membership, boolean visible, Hide hide)
            throws Exception {
        var file = directory.resolve(playerId + ".txt");
        Set<String> seen = Files.notExists(file) ? Set.of() : new HashSet<>(Files.readAllLines(file));
        var current = new HashSet<>(membership.values());
        if (seen.equals(current)) return;
        var unseen = new HashSet<>(current);
        unseen.removeAll(seen);
        // Previously we tracked waypoint IDs. Don't hide an existing player's visible pins
        // just because they moved out of the default Global group.
        var migrated = new HashMap<String,String>();
        membership.forEach((id, key) -> {
            if (seen.contains(id) && !seen.contains(key)) migrated.put(id, key);
        });
        unseen.removeAll(migrated.values());
        Files.createDirectories(directory);
        var temp = Files.createTempFile(directory, "seen-", ".tmp");
        try {
            Files.write(temp, current);
            if (visible) unseen.clear();
            if (!unseen.isEmpty() || !migrated.isEmpty()) hide.apply(unseen, migrated);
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
