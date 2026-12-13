package dev.youssef.mdview.util;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;

public final class SafeLink {
    private SafeLink() {}

    public static URI parse(String destination) {
        if (destination == null || destination.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(destination.strip());
            String scheme = uri.getScheme();
            if (scheme == null) {
                return null;
            }
            return switch (scheme.toLowerCase(Locale.ROOT)) {
                case "http", "https", "mailto" -> uri;
                default -> null;
            };
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public static Path resolveLocal(String destination, Path sourcePath) {
        if (destination == null || destination.isBlank() || sourcePath == null) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(destination.strip());
        } catch (IllegalArgumentException e) {
            return null;
        }
        if (uri.isAbsolute() || uri.getScheme() != null) {
            return null;
        }
        String pathPart = uri.getPath();
        if (pathPart == null || pathPart.isBlank()) {
            return null;
        }
        Path relative;
        try {
            relative = Path.of(pathPart);
        } catch (InvalidPathException e) {
            return null;
        }
        if (relative.isAbsolute()) {
            return null;
        }
        Path base = sourcePath.toAbsolutePath().normalize().getParent();
        if (base == null) {
            return null;
        }
        Path resolved = base.resolve(relative).normalize();
        if (!resolved.startsWith(base) || !Files.isRegularFile(resolved)) {
            return null;
        }
        try {
            Path realBase = base.toRealPath();
            Path realResolved = resolved.toRealPath();
            return realResolved.startsWith(realBase) ? realResolved : null;
        } catch (IOException e) {
            return null;
        }
    }
}
