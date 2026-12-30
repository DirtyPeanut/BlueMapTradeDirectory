package com.dirtypeanut.tradedirectory;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Read only named templates. Never load classes from the pending update. */
public final class WebBundle {
    private final String prefix;
    private final Set<String> files;
    private final Map<String,String> active;

    public WebBundle(String prefix, String... files) {
        this(prefix, Set.of(files), Map.of());
    }

    private WebBundle(String prefix, Set<String> files, Map<String,String> active) {
        this.prefix = prefix;
        this.files = files;
        this.active = active;
    }

    public String text(String name) throws IOException {
        if (!files.contains(name)) throw new IOException("Unexpected template " + name);
        var value = active.get(name);
        if (value != null) return value;
        try (var stream = WebBundle.class.getResourceAsStream("/" + prefix + name)) {
            if (stream == null) throw new IOException("Missing template " + name);
            return new String(stream.readAllBytes(), UTF_8);
        }
    }

    private static Set<String> names(ZipFile zip) throws IOException {
        Set<String> names = new HashSet<>();
        for (var entries = zip.entries(); entries.hasMoreElements();) {
            var entry = entries.nextElement();
            if (!entry.isDirectory() && !names.add(entry.getName()))
                throw new IOException("Duplicate JAR entry " + entry.getName());
        }
        return names;
    }

    private static byte[] read(ZipFile zip, String name) throws IOException {
        var entry = zip.getEntry(name);
        int limit = 2_000_000;
        if (entry == null || entry.getSize() <= 0 || entry.getSize() > limit)
            throw new IOException("Missing, empty or oversized JAR entry " + name);
        try (var stream = zip.getInputStream(entry)) {
            byte[] data = stream.readNBytes(limit + 1);
            var crc = new CRC32();
            crc.update(data);
            if (data.length != entry.getSize() || crc.getValue() != entry.getCrc())
                throw new IOException("Damaged JAR entry " + name);
            return data;
        }
    }

    public WebBundle staged(Path installed, Path updateFolder) throws IOException {
        Path update = updateFolder.resolve(installed.getFileName());
        if (!Files.isRegularFile(update, LinkOption.NOFOLLOW_LINKS) || Files.isSameFile(installed, update))
            throw new IOException("Stage a matching JAR at " + update);
        Map<String,String> templates = new HashMap<>();
        try (var current = new ZipFile(installed.toFile()); var pending = new ZipFile(update.toFile())) {
            var entries = names(current);
            if (!entries.equals(names(pending))) throw new IOException("JAR contents differ. Restart required.");
            for (var name : entries) {
                if (name.startsWith(prefix) && files.contains(name.substring(prefix.length()))) continue;
                if (!Arrays.equals(read(current,name), read(pending,name)))
                    throw new IOException("Non-web change in " + name + ". Restart required.");
            }
            for (String name : files) {
                var text = UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(read(pending,prefix + name))).toString();
                if (text.isBlank()) throw new IOException("Blank template " + name);
                templates.put(name,text);
            }
        }
        return new WebBundle(prefix,files,Map.copyOf(templates));
    }

    /** Prepare every replacement before touching the site. Publish HTML last. */
    public static void publish(Path root, Map<String,byte[]> assets) throws IOException {
        Files.createDirectories(root);
        Map<Path,Path> pending = new LinkedHashMap<>();
        Map<Path,byte[]> previous = new LinkedHashMap<>();
        try {
            for (var asset : assets.entrySet()) {
                var target = root.resolve(asset.getKey());
                if (Files.isSymbolicLink(target)) throw new IOException("Refusing symbolic link " + target);
                byte[] old = Files.exists(target) ? Files.readAllBytes(target) : null;
                if (Arrays.equals(old,asset.getValue())) continue;
                var temp = Files.createTempFile(root,".publish-",".tmp");
                pending.put(target,temp);
                Files.write(temp,asset.getValue());
                previous.put(target,old);
            }
            for (var change : pending.entrySet()) {
                try {
                    Files.move(change.getValue(),change.getKey(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unsupported) {
                    Files.move(change.getValue(),change.getKey(),StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException failure) {
            for (var change : previous.entrySet()) {
                if (Files.exists(pending.get(change.getKey()))) continue;
                try {
                    if (change.getValue() == null) Files.deleteIfExists(change.getKey());
                    else Files.write(change.getKey(),change.getValue());
                } catch (IOException rollback) { failure.addSuppressed(rollback); }
            }
            throw failure;
        } finally {
            for (var temp : pending.values()) Files.deleteIfExists(temp);
        }
    }
}
