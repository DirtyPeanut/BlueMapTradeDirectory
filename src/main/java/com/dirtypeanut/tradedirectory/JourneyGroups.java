package com.dirtypeanut.tradedirectory;

import java.lang.reflect.Method;
import java.util.*;

/** Only manage groups bearing our mod ID and a tag bound to the group's own GUID. */
final class JourneyGroups {
    private final Object api;
    private final String mod, tag;
    private final Method list, find, save, delete, create, guid, owner, data, mark, name, enabled, persistent, rename, copy;
    private final Map<String, String> byLayer = new HashMap<>();
    private final Map<String, String> byId = new HashMap<>();

    JourneyGroups(ClassLoader loader, Class<?> server, Class<?> factory, Object api, String mod) throws Exception {
        this.api = api;
        this.mod = mod;
        tag = mod + ":group";
        var group = loader.loadClass("journeymap.api.v2.common.waypoint.WaypointGroup");
        list = server.getMethod("getAllGlobalGroups");
        find = server.getMethod("getGlobalGroup", String.class);
        save = server.getMethod("addGlobalGroup", group);
        delete = server.getMethod("deleteGlobalGroup", String.class, boolean.class);
        create = factory.getMethod("createWaypointGroup", String.class, String.class);
        guid = group.getMethod("getGuid");
        owner = group.getMethod("getModId");
        data = group.getMethod("getCustomData", String.class);
        mark = group.getMethod("setCustomData", String.class, String.class);
        name = group.getMethod("getName");
        rename = group.getMethod("setName", String.class);
        copy = factory.getMethod("fromGroupJsonString", String.class);
        enabled = group.getMethod("setEnabled", boolean.class);
        persistent = group.getMethod("setPersistent", boolean.class);
    }

    private String layerOf(Object group, String id) throws Exception {
        if (group == null || id == null || id.isBlank() || !mod.equals(owner.invoke(group))
                || !id.equals(guid.invoke(group))) return null;
        var value = (String) data.invoke(group, tag);
        return value != null && value.startsWith(id + ":") ? value.substring(id.length() + 1) : null;
    }

    boolean owns(String id) throws Exception {
        return layerOf(find.invoke(api, id), id) != null;
    }

    boolean prepare(Collection<WaypointStore.Point> points) throws Exception {
        byId.clear();
        byLayer.clear();
        for (Object group : (List<?>) list.invoke(api)) {
            var id = (String) guid.invoke(group);
            var layer = layerOf(group, id);
            if (layer == null) continue;
            byId.put(id, layer);
            byLayer.merge(layer, id, (a,b) -> a.compareTo(b) < 0 ? a : b);
        }
        var desired = new LinkedHashMap<String,String>();
        for (var point : points) {
            var layer = Objects.requireNonNull(point.layer());
            var label = Objects.requireNonNull(point.group());
            var previous = desired.putIfAbsent(layer, label);
            if (previous != null && !previous.equals(label))
                throw new IllegalArgumentException("Conflicting JourneyMap labels for " + layer);
        }
        boolean changed = false;
        for (var entry : desired.entrySet()) {
            var layer = entry.getKey();
            var label = entry.getValue();
            var id = byLayer.get(layer);
            Object group;
            if (id == null) {
                group = create.invoke(null, mod, label);
                id = (String) guid.invoke(group);
                if (id == null || id.isBlank() || find.invoke(api, id) != null)
                    throw new IllegalStateException("JourneyMap did not generate a new group ID");
                mark.invoke(group, tag, id + ":" + layer);
                enabled.invoke(group, true);
                persistent.invoke(group, true);
            } else {
                var existing = find.invoke(api, id);
                if (!layer.equals(layerOf(existing, id))) throw new IllegalStateException("Group ownership changed");
                if (label.equals(name.invoke(existing))) continue;
                // JourneyMap returns live groups. A cancelled rename must not change the original.
                group = copy.invoke(null, existing.toString());
                rename.invoke(group, label);
            }
            if (!layer.equals(layerOf(group, id))) throw new IllegalStateException("Lost JourneyMap group identity");
            save.invoke(api, group);
            var saved = find.invoke(api, id);
            if (!layer.equals(layerOf(saved, id)) || !label.equals(name.invoke(saved)))
                throw new IllegalStateException("JourneyMap declined a global group change");
            byLayer.put(layer, id);
            byId.put(id, layer);
            changed = true;
        }
        return changed;
    }

    String id(String layer) throws Exception {
        var id = byLayer.get(layer);
        if (id == null || !layer.equals(layerOf(find.invoke(api, id), id)))
            throw new IllegalStateException("Missing JourneyMap group " + layer);
        return id;
    }

    String layer(String id) {
        var layer = byId.get(id);
        return layer != null && id.equals(byLayer.get(layer)) ? layer : null;
    }

    String label(String id) throws Exception {
        return layer(id) == null ? null : (String) name.invoke(find.invoke(api, id));
    }

    boolean prune(Set<String> used) throws Exception {
        boolean changed = false;
        for (var id : byId.keySet()) {
            if (used.contains(id) || !owns(id)) continue;
            delete.invoke(api, id, false);
            if (find.invoke(api, id) != null) throw new IllegalStateException("JourneyMap declined group removal");
            changed = true;
        }
        return changed;
    }
}
