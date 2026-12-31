package com.dirtypeanut.tradedirectory;

import org.bukkit.plugin.Plugin;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * JourneyMap Paper 6.0.12. Resolve the optional plugin's own classes before doing any writes.
 * All calls must run on the server thread after JourneyMap has started.
 */
public final class JourneyMapAdapter implements WaypointStore {
    private final String MOD_ID;
    private final String SIGN_KEY;
    private final JourneyGroups groups;
    private final Method getGroupId, disableGroup, disabledGroups, disabledPoints;

    private final Plugin plugin;
    private final Object api;
    private final Method list, find, save, delete;
    private final Constructor<?> blockPos;
    private final Method createWaypoint, fromJson;
    private final Method getGuid, getModId, getCustomData, setCustomData, setGroupId;
    private final Method getName, getDescription, getDimension, getX, getY, getZ;
    private final Method getIcon, setIcon, parseIdentifier;
    private final Method setName, setDescription, setDimension, setDimensions, setPos, setPersistent;
    private final Method getInstance, getHandler, broadcastGlobalScope;
    private final Method getPlayerData, getPlayer, disableWaypoint, setDirty, sendGlobalScope;

    public JourneyMapAdapter(Plugin journeyMap,String namespace) throws Exception {
        MOD_ID=namespace+"homes";
        SIGN_KEY=MOD_ID+":home";
        plugin = journeyMap;
        var loader = journeyMap.getClass().getClassLoader();
        var server = loader.loadClass("journeymap.api.server.ServerAPI");
        var waypoint = loader.loadClass("journeymap.api.v2.common.waypoint.Waypoint");
        var factory = loader.loadClass("journeymap.api.v2.common.waypoint.WaypointFactory");
        var pos = loader.loadClass("net.minecraft.core.BlockPos");
        api = server.getField("INSTANCE").get(null);
        groups = new JourneyGroups(loader, server, factory, api, MOD_ID);
        getGroupId = loader.loadClass("journeymap.common.waypoint.WaypointImpl").getMethod("getGroupId");
        list = server.getMethod("getGlobalWaypoints");
        find = server.getMethod("getGlobalWaypoint", String.class);
        save = server.getMethod("addGlobalWaypoint", waypoint);
        delete = server.getMethod("deleteGlobalWaypoint", String.class);
        blockPos = pos.getConstructor(int.class, int.class, int.class);
        createWaypoint = factory.getMethod("createWaypoint", String.class, pos, String.class, String.class, boolean.class);
        fromJson = factory.getMethod("fromWaypointJsonString", String.class);
        getGuid = waypoint.getMethod("getGuid");
        getModId = waypoint.getMethod("getModId");
        getCustomData = waypoint.getMethod("getCustomData", String.class);
        setCustomData = waypoint.getMethod("setCustomData", String.class, String.class);
        getName = waypoint.getMethod("getName");
        getDescription = waypoint.getMethod("getDescription");
        getDimension = waypoint.getMethod("getPrimaryDimension");
        getX = waypoint.getMethod("getX");
        getY = waypoint.getMethod("getY");
        getZ = waypoint.getMethod("getZ");
        getIcon = waypoint.getMethod("getIconIdentifier");
        setIcon = waypoint.getMethod("setIconIdentifier", getIcon.getReturnType());
        parseIdentifier = getIcon.getReturnType().getMethod("parse", String.class);
        setName = waypoint.getMethod("setName", String.class);
        setDescription = waypoint.getMethod("setDescription", String.class);
        setDimension = waypoint.getMethod("setPrimaryDimension", String.class);
        setDimensions = waypoint.getMethod("setDimensions", Collection.class);
        setPos = waypoint.getMethod("setPos", int.class, int.class, int.class);
        setPersistent = waypoint.getMethod("setPersistent", boolean.class);

        // The v2 factory defaults to a personal group. Global placement and live
        // broadcasts are exposed by JourneyMap's implementation, outside the v2 interface.
        setGroupId = loader.loadClass("journeymap.common.waypoint.WaypointImpl")
                .getMethod("setGroupId", String.class);
        var jm = loader.loadClass("journeymap.common.Journeymap");
        getInstance = jm.getMethod("getInstance");
        getHandler = jm.getMethod("getServerWaypointHandler");
        broadcastGlobalScope = getHandler.getReturnType().getMethod("broadcastGlobalScope");
        var playerData = loader.loadClass("journeymap.common.nbt.PlayerData");
        getPlayerData = playerData.getMethod("getPlayerData");
        getPlayer = playerData.getMethod("getPlayer", UUID.class);
        disableWaypoint = getPlayer.getReturnType().getMethod("addDisabledGlobalWaypointId", String.class);
        disableGroup = getPlayer.getReturnType().getMethod("addDisabledGlobalGroupId", String.class);
        disabledPoints = getPlayer.getReturnType().getMethod("getDisabledGlobalWaypointIds");
        disabledGroups = getPlayer.getReturnType().getMethod("getDisabledGlobalGroupIds");
        setDirty = playerData.getMethod("setDirty");
        sendGlobalScope = getHandler.getReturnType().getMethod("sendGlobalScopeToPlayer",
                loader.loadClass("net.minecraft.server.level.ServerPlayer"));
    }

    private void requireEnabled() {
        if (!plugin.isEnabled()) throw new IllegalStateException("JourneyMap is disabled");
    }

    private String signKey(Object waypoint) throws Exception {
        if (waypoint == null || !MOD_ID.equals(getModId.invoke(waypoint))) return null;
        // A player copying a waypoint may also copy its custom data. Never
        // claim that copy if JourneyMap assigned it a different GUID.
        var guid = (String) getGuid.invoke(waypoint);
        var tag = (String) getCustomData.invoke(waypoint, SIGN_KEY);
        if (guid == null || guid.isBlank() || tag == null || !tag.startsWith(guid + ":")) return null;
        var key = tag.substring(guid.length() + 1);
        return key.isBlank() ? null : key;
    }

    @Override
    public boolean prepareGroups(Collection<Point> points) throws Exception {
        requireEnabled();
        return groups.prepare(points);
    }

    @Override
    public boolean pruneGroups() throws Exception {
        requireEnabled();
        var used = new HashSet<String>();
        for (Object waypoint : (List<?>) list.invoke(api)) used.add((String) getGroupId.invoke(waypoint));
        return groups.prune(used);
    }

    @Override
    public List<Existing> owned() throws Exception {
        requireEnabled();
        var result = new ArrayList<Existing>();
        for (Object waypoint : (List<?>) list.invoke(api)) {
            var key = signKey(waypoint);
            if (key == null) continue;
            var group = (String) getGroupId.invoke(waypoint);
            var point = new Point(key, (String) getName.invoke(waypoint),
                    Objects.toString(getDescription.invoke(waypoint), ""), (String) getDimension.invoke(waypoint),
                    (int) getX.invoke(waypoint), (int) getY.invoke(waypoint), (int) getZ.invoke(waypoint),
                    Objects.toString(getIcon.invoke(waypoint), ""),
                    groups.label(group), groups.layer(group));
            result.add(new Existing((String) getGuid.invoke(waypoint), point));
        }
        return result;
    }

    @Override
    public void create(Point point) throws Exception {
        requireEnabled();
        var pos = blockPos.newInstance(point.x(), point.y(), point.z());
        var waypoint = createWaypoint.invoke(null, MOD_ID, pos, point.name(), point.dimension(), true);
        var guid = (String) getGuid.invoke(waypoint);
        if (guid == null || guid.isBlank() || find.invoke(api, guid) != null) {
            throw new IllegalStateException("JourneyMap did not generate a new waypoint ID");
        }
        setCustomData.invoke(waypoint, SIGN_KEY, guid + ":" + point.key());
        setDescription.invoke(waypoint, point.description());
        persist(waypoint, guid, point);
    }

    @Override
    public void update(String guid, Point point) throws Exception {
        requireEnabled();
        var current = find.invoke(api, guid);
        if (!point.key().equals(signKey(current))) {
            throw new IllegalStateException("JourneyMap waypoint no longer belongs to this sign");
        }
        // The API returns live objects and permits listeners to cancel saves.
        // JourneyMap's JSON round trip preserves the GUID without mutating stored data.
        var waypoint = fromJson.invoke(null, current.toString());
        setName.invoke(waypoint, point.name());
        setDescription.invoke(waypoint, point.description());
        setPos.invoke(waypoint, point.x(), point.y(), point.z());
        setDimension.invoke(waypoint, point.dimension());
        setDimensions.invoke(waypoint, List.of(point.dimension()));
        setPersistent.invoke(waypoint, true);
        persist(waypoint, guid, point);
    }

    private void persist(Object waypoint, String guid, Point point) throws Exception {
        if (!guid.equals(getGuid.invoke(waypoint)) || !point.key().equals(signKey(waypoint))) {
            throw new IllegalStateException("JourneyMap did not preserve sign ownership");
        }
        setIcon.invoke(waypoint, parseIdentifier.invoke(null, point.icon()));
        var group = groups.id(point.layer());
        setGroupId.invoke(waypoint, group);
        save.invoke(api, waypoint);
        if (find.invoke(api, guid) != waypoint || !group.equals(getGroupId.invoke(waypoint))) {
            throw new IllegalStateException("JourneyMap declined a global waypoint change");
        }
    }

    @Override
    public void remove(String guid) throws Exception {
        requireEnabled();
        var current = find.invoke(api, guid);
        if (current == null) return;
        if (signKey(current) == null || !guid.equals(getGuid.invoke(current))) {
            throw new IllegalStateException("Refusing to delete an unrelated JourneyMap waypoint");
        }
        delete.invoke(api, guid);
        if (find.invoke(api, guid) != null)
            throw new IllegalStateException("JourneyMap declined a global waypoint removal");
    }

    /** A player chooses visibility per group. Keep individual IDs only for ungrouped pins during upgrade. */
    Map<String, String> visibilityIds() throws Exception {
        requireEnabled();
        var ids = new HashMap<String, String>();
        for (var waypoint : (List<?>) list.invoke(api)) {
            if (signKey(waypoint) == null) continue;
            var id = (String) getGuid.invoke(waypoint);
            var group = (String) getGroupId.invoke(waypoint);
            ids.put(id, group != null && groups.owns(group) ? "group:" + group : id);
        }
        return ids;
    }

    // A migrated group starts visible only if some previously seen member was visible.
    // Never rewrite individual toggles, even when all members were hidden.
    static Set<String> hiddenGroups(Map<String,String> moved, boolean globalHidden, Set<?> hiddenPoints) {
        var hidden = new HashSet<>(moved.values());
        if (!globalHidden) moved.forEach((id, group) -> {
            if (!hiddenPoints.contains(id)) hidden.remove(group);
        });
        return hidden;
    }

    void hideForPlayer(UUID playerId, Collection<String> unseen, Map<String,String> migrated) throws Exception {
        requireEnabled();
        var data = getPlayerData.invoke(null);
        var preferences = getPlayer.invoke(data, playerId);
        var hide = new HashSet<>(unseen);
        if (!migrated.isEmpty()) hide.addAll(hiddenGroups(migrated,
                ((Set<?>) disabledGroups.invoke(preferences)).contains("journeymap_global_default"),
                (Set<?>) disabledPoints.invoke(preferences)));
        if (hide.isEmpty()) return;
        for (var key : hide) {
            if (key.startsWith("group:")) {
                var id = key.substring(6);
                if (!groups.owns(id)) throw new IllegalStateException("Unrelated JourneyMap group");
                disableGroup.invoke(preferences, id);
            } else {
                var waypoint = find.invoke(api, key);
                if (signKey(waypoint) == null || !key.equals(getGuid.invoke(waypoint)))
                    throw new IllegalStateException("Unrelated JourneyMap waypoint");
                disableWaypoint.invoke(preferences, key);
            }
        }
        setDirty.invoke(data);

        var player = plugin.getServer().getPlayer(playerId);
        if (player != null) {
            var handle = player.getClass().getMethod("getHandle").invoke(player);
            sendGlobalScope.invoke(getHandler.invoke(getInstance.invoke(null)), handle);
        }
    }

    @Override
    public void broadcast() throws Exception {
        requireEnabled();
        var handler = getHandler.invoke(getInstance.invoke(null));
        broadcastGlobalScope.invoke(handler);
    }
}
