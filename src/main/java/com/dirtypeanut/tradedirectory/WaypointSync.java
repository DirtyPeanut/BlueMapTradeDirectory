package com.dirtypeanut.tradedirectory;

import java.util.Collection;
import java.util.LinkedHashMap;

public final class WaypointSync {
    private boolean pendingBroadcast;
    private WaypointStore initialized;
    public interface BeforeBroadcast { void run() throws Exception; }

    public boolean apply(WaypointStore store, Collection<WaypointStore.Point> desired) throws Exception {
        return apply(store, desired, () -> {});
    }

    public boolean apply(WaypointStore store, Collection<WaypointStore.Point> desired, BeforeBroadcast before) throws Exception {
        var remaining = new LinkedHashMap<String, WaypointStore.Point>();
        for (var point : desired) {
            if (remaining.putIfAbsent(point.key(), point) != null)
                throw new IllegalArgumentException("Duplicate waypoint key " + point.key());
        }
        pendingBroadcast |= store.prepareGroups(desired);
        for (var current : store.owned()) {
            var point = remaining.remove(current.point().key());
            if (current.point().equals(point)) continue;
            pendingBroadcast = true;
            if (point == null) store.remove(current.guid());
            else store.update(current.guid(), point);
        }
        for (var point : remaining.values()) {
            pendingBroadcast = true;
            store.create(point);
        }
        pendingBroadcast |= store.pruneGroups();
        // A restart can leave the store up to date before online players receive defaults.
        if (pendingBroadcast || (!desired.isEmpty() && initialized != store)) before.run();
        initialized = desired.isEmpty() ? null : store;
        if (!pendingBroadcast) return false;
        store.broadcast();
        pendingBroadcast = false;
        return true;
    }
}
