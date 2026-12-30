package com.dirtypeanut.tradedirectory;

import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import java.io.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import static java.nio.charset.StandardCharsets.UTF_8;

class WebBundleTest {
    private static void jar(Path file, String code, String page) throws IOException {
        try (var zip = new ZipOutputStream(Files.newOutputStream(file))) {
            for (var item : Map.of("backend.class",code,"site/main.js",page).entrySet()) {
                zip.putNextEntry(new ZipEntry(item.getKey()));
                zip.write(item.getValue().getBytes(UTF_8));
                zip.closeEntry();
            }
        }
    }

    @Test void acceptsOnlyCompleteWebChanges(@TempDir Path dir) throws Exception {
        var original = dir.resolve("addon.jar");
        var updates = Files.createDirectory(dir.resolve("updates"));
        var staged = updates.resolve("addon.jar");
        var bundle = new WebBundle("site/","main.js");
        jar(original,"v1","a");
        assertThrows(IOException.class, () -> bundle.staged(original,updates));
        jar(staged,"v2","b");
        assertThrows(IOException.class, () -> bundle.staged(original,updates));
        jar(staged,"v1"," ");
        assertThrows(IOException.class, () -> bundle.staged(original,updates));
        jar(staged,"v1","b");
        var live = bundle.staged(original,updates);
        assertThrows(IOException.class, () -> live.text("../backend.class"));
        Files.writeString(staged,"incomplete upload");
        assertThrows(IOException.class, () -> bundle.staged(original,updates));
        assertEquals("b",live.text("main.js"));
    }

    @Test void failurePreparingSecondFilePreservesSite(@TempDir Path dir) throws Exception {
        var js = Files.writeString(dir.resolve("main.js"),"old");
        var html = Files.createDirectory(dir.resolve("page.html"));
        Map<String,byte[]> updates = new LinkedHashMap<>();
        updates.put("main.js","new".getBytes(UTF_8));
        updates.put("page.html","page".getBytes(UTF_8));
        assertThrows(IOException.class, () -> WebBundle.publish(dir,updates));
        assertEquals("old",Files.readString(js));
        Files.delete(html);
        WebBundle.publish(dir,updates);
        assertEquals("new",Files.readString(js));
        assertEquals("page",Files.readString(html));
        var time = Files.getLastModifiedTime(js);
        WebBundle.publish(dir,updates);
        assertEquals(time,Files.getLastModifiedTime(js));
    }
}
