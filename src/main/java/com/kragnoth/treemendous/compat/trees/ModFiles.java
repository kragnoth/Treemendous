package com.kragnoth.treemendous.compat.trees;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.neoforged.fml.ModList;
import net.neoforged.neoforgespi.language.IModFileInfo;
import net.neoforged.neoforgespi.locating.IModFile;
import org.jspecify.annotations.Nullable;

/** Reads files straight from the installed mods' jars, for the time before any resource or data pack is loaded. */
final class ModFiles {
    private static @Nullable List<IModFile> jars;

    private ModFiles() {}

    /** Every mod file, in an order that is the same on every machine. */
    private static synchronized List<IModFile> jars() {
        if (jars == null) {
            jars = ModList.get().getModFiles().stream().sorted(Comparator.comparing(IModFileInfo::moduleName)).map(IModFileInfo::getFile).toList();
        }
        return jars;
    }

    static boolean exists(final String path) {
        return jars().stream().anyMatch(jar -> Files.isRegularFile(jar.findResource(path.split("/"))));
    }

    static byte @Nullable [] read(final String path) {
        for (IModFile jar : jars()) {
            Path file = jar.findResource(path.split("/"));
            if (Files.isRegularFile(file)) {
                try {
                    return Files.readAllBytes(file);
                } catch (IOException e) {
                    ModdedTrees.LOGGER.warn("Cannot read {}", path, e);
                }
            }
        }
        return null;
    }

    static @Nullable String readText(final String path) {
        byte[] bytes = read(path);
        return bytes == null ? null : new String(bytes, StandardCharsets.UTF_8);
    }

    static @Nullable JsonElement readJson(final String path) {
        String text = readText(path);
        try {
            return text == null ? null : JsonParser.parseString(text);
        } catch (JsonParseException e) {
            ModdedTrees.LOGGER.warn("Cannot parse {}", path, e);
            return null;
        }
    }

    /** @param folder a top folder such as {@code data}; paths are given to {@code path} with it and with forward slashes */
    static void visit(final String folder, final Predicate<String> path, final BiConsumer<String, String> textConsumer) {
        for (IModFile jar : jars()) {
            Path root = jar.findResource(folder);
            if (!Files.isDirectory(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                for (Path file : files.sorted().toList()) {
                    String name = folder + "/" + root.relativize(file).toString().replace('\\', '/');
                    if (path.test(name) && Files.isRegularFile(file)) {
                        textConsumer.accept(name, Files.readString(file));
                    }
                }
            } catch (IOException e) {
                ModdedTrees.LOGGER.warn("Cannot read {} of {}", folder, jar.getFileName(), e);
            }
        }
    }
}
