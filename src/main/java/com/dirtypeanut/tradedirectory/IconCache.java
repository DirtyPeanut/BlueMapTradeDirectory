// Shared with DirtyPeanut/BlueMapSignMarkersExtended (MIT).
package com.dirtypeanut.tradedirectory;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

/** Uses BlueMap's cached client as data only. Never executes client code or downloads assets. */
record IconCache(Path blueMap, String version) {
    private static final String RENDERER = "v2";
    private static final Pattern DATA = Pattern.compile(
            "^\\s*\"?data\"?\\s*[:=]\\s*(?:\"((?:\\\\.|[^\"\\\\])*)\"|([^#,\\s]+))");

    Path client() throws IOException {
        if (!version.matches("[a-zA-Z0-9._+-]+")) throw new IOException("Invalid Minecraft version");
        Path data = Path.of("bluemap");
        var core = blueMap.resolve("core.conf");
        if (Files.isRegularFile(core)) {
            for (String line : Files.readAllLines(core)) {
                var match = DATA.matcher(line);
                if (match.find()) {
                    var value = match.group(1) == null ? match.group(2) :
                            com.google.gson.JsonParser.parseString("\"" + match.group(1) + "\"").getAsString();
                    data = Path.of(value);
                }
            }
        }
        return data.resolve("minecraft-client-" + version + ".jar");
    }

    private static String fingerprint(Path file) throws IOException {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            try (var in = new DigestInputStream(Files.newInputStream(file), digest)) {
                in.transferTo(OutputStream.nullOutputStream());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    Path prepare() throws IOException {
        var source = client();
        if (!Files.isRegularFile(source)) throw new IOException("BlueMap client cache missing: " + source);
        var cache = Files.createDirectories(source.resolveSibling("item-icon-cache"));
        var target = cache.resolve("icons-" + RENDERER + "-" + version + "-" + fingerprint(source) + ".zip");
        // Paper gives each plugin its own class loader. Lock the canonical archive
        // name across loaders so simultaneous starts cannot render two catalogs.
        synchronized (target.toFile().getCanonicalPath().intern()) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            return prepareLocked(source,cache,target);
        }
    }

    private static Path prepareLocked(Path source, Path cache, Path target) throws IOException {
        if (Files.isRegularFile(target)) {
            try {
                DirectoryAssets.validate(target);
                // Reading each entry to EOF checks its CRC, including cached image data.
                try (var zip = new ZipInputStream(new BufferedInputStream(Files.newInputStream(target)))) {
                    while (zip.getNextEntry() != null) {
                        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
                        zip.closeEntry();
                    }
                }
                return target;
            } catch (InterruptedIOException e) {
                throw e;
            } catch (IOException | RuntimeException corrupt) {
                // Replace damaged caches only after a complete, validated rebuild.
            }
        }
        var tmp = Files.createTempFile(cache,"icons-", ".tmp");
        try {
            VanillaIcons.generate(source,tmp);
            DirectoryAssets.validate(tmp);
            if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
            try {
                Files.move(tmp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(tmp,target,StandardCopyOption.REPLACE_EXISTING);
            }
            return target;
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
