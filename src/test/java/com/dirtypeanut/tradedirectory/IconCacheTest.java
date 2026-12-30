package com.dirtypeanut.tradedirectory;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class IconCacheTest {
    static void client(Path dir) throws IOException {
        var data = Files.createDirectories(dir.resolve("test data"));
        Files.writeString(dir.resolve("core.conf"), "# data: ignored\ndata = \"" +
                data.toString().replace('\\','/') + "\" # relative to server\n");
        try (var zip = new ZipOutputStream(Files.newOutputStream(data.resolve("minecraft-client-26.3.jar")))) {
            zip.putNextEntry(new ZipEntry("assets/minecraft/items/carrot.json"));
            zip.write("""
                    {"model":{"type":"minecraft:model","model":"minecraft:item/carrot"}}
                    """.getBytes());
            zip.putNextEntry(new ZipEntry("assets/minecraft/models/item/carrot.json"));
            zip.write("""
                    {"textures":{"layer0":"minecraft:item/carrot"}}
                    """.getBytes());
            zip.putNextEntry(new ZipEntry("assets/minecraft/textures/item/carrot.png"));
            var texture = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);
            texture.setRGB(0,0,0xffee8800);
            ImageIO.write(texture,"png",zip);
        }
    }

    @Test
    void missingSharedArchiveIsRenderedFromBlueMapOnly(@TempDir Path dir) throws Exception {
        var blueMap = Files.createDirectory(dir.resolve("BlueMap"));
        client(blueMap);
        var privateFolder = Files.createDirectory(dir.resolve("BlueMapSignMarkers"));
        var cache = new IconCache(blueMap, "26.3");
        var shared = cache.prepare();
        assertEquals(blueMap.resolve("test data/item-icon-cache"), shared.getParent());
        var other = Files.move(shared, Files.createDirectory(privateFolder.resolve("cache")).resolve(shared.getFileName()));
        try (var archive = FileSystems.newFileSystem(other)) {
            Files.writeString(archive.getPath("/private.txt"), "private");
        }
        byte[] original = Files.readAllBytes(other);
        assertEquals(shared, cache.prepare());
        try (var archive = FileSystems.newFileSystem(shared)) {
            assertTrue(Files.exists(archive.getPath("/carrot.png")));
            assertFalse(Files.exists(archive.getPath("/private.txt")));
        }
        assertArrayEquals(original, Files.readAllBytes(other));
        Files.setLastModifiedTime(shared, FileTime.fromMillis(100000));
        var stamp = Files.getLastModifiedTime(shared);
        assertEquals(shared, cache.prepare());
        assertEquals(stamp, Files.getLastModifiedTime(shared));
    }
}
