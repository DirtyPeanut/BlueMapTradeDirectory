package com.dirtypeanut.tradedirectory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class WaypointVisibilityTest {
    @TempDir Path directory;

    @Test void defaultsApplyOncePerPlayerAndGroup() throws Exception {
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        var hidden = new HashSet<String>();
        var original = Map.of("a","group:park", "b","group:farm");
        WaypointVisibility.initialize(directory, first, original, false, (ids,m) -> hidden.addAll(ids));
        assertEquals(Set.of("group:park","group:farm"), hidden);
        hidden.remove("group:park");
        var more = Map.of("a","group:park","b","group:farm","c","group:park");
        WaypointVisibility.initialize(directory, first, more, false, (ids,m) -> fail("reset opt-in"));
        assertEquals(Set.of("group:farm"), hidden);
        var other = new HashSet<String>();
        WaypointVisibility.initialize(directory, second, more, false, (ids,m) -> other.addAll(ids));
        assertEquals(Set.of("group:park","group:farm"), other);
    }

    @Test void existingPinsKeepTheirVisibilityAndNewGroupsGetDefaults() throws Exception {
        var id = UUID.randomUUID();
        Files.write(directory.resolve(id + ".txt"), List.of("old","other"));
        var points = Map.of("old","group:a","other","group:a","new","group:b");
        WaypointVisibility.initialize(directory,id,points,false,(hide,moved) -> {
            assertEquals(Map.of("old","group:a","other","group:a"),moved);
            assertEquals(Set.of("group:b"),hide);
        });
        assertEquals(Set.of("group:a","group:b"),new HashSet<>(Files.readAllLines(directory.resolve(id + ".txt"))));
        WaypointVisibility.initialize(directory,id,points,false,(hide,moved) -> fail("repeated migration"));
    }

    @Test void migrationRespectsIndividualAndGlobalVisibility() {
        var moved = Map.of("a","farm","b","farm","c","portal");
        assertEquals(Set.of(),JourneyMapAdapter.hiddenGroups(moved,false,Set.of("a")));
        assertEquals(Set.of("portal"),JourneyMapAdapter.hiddenGroups(moved,false,Set.of("b","c")));
        assertEquals(Set.of("farm","portal"),JourneyMapAdapter.hiddenGroups(moved,false,moved.keySet()));
        assertEquals(Set.of("farm","portal"),JourneyMapAdapter.hiddenGroups(moved,true,Set.of()));
    }

    @Test void changingDefaultsDoesNotResetPreviouslyVisibleGroups() throws Exception {
        var id = UUID.randomUUID();
        var hidden = new HashSet<String>();
        WaypointVisibility.initialize(directory,id,Map.of("a","group:old"),true,(ids,m) -> fail());
        WaypointVisibility.initialize(directory,id,Map.of("a","group:old","b","group:new"),false,(ids,m) -> hidden.addAll(ids));
        assertEquals(Set.of("group:new"),hidden);
    }

    @Test void failedWriteDoesNotConsumeFirstView() throws Exception {
        var id = UUID.randomUUID();
        var points = Map.of("a","group:park");
        assertThrows(IllegalStateException.class, () -> WaypointVisibility.initialize(directory, id,
                points, false, (ids,m) -> { throw new IllegalStateException(); }));
        var hidden = new HashSet<String>();
        WaypointVisibility.initialize(directory,id,points,false,(ids,m) -> hidden.addAll(ids));
        assertEquals(Set.of("group:park"),hidden);
    }
}
