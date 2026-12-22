package com.kragnoth.treemendous.compat.trees;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.neoforged.fml.ModList;
import net.neoforged.fml.jarcontents.JarContents;
import net.neoforged.fml.jarcontents.JarResource;
import org.jspecify.annotations.Nullable;

/** Reads files straight from the installed mods' jars, for the time before any resource or data pack is loaded. */
final class ModFiles {
    private static @Nullable List<JarContents> jars;

    private ModFiles() {}

    /** Every mod file, in an order that is the same on every machine. */
    private static synchronized List<JarContents> jars() {
        if (jars == null) {
            List<JarContents> list = new ArrayList<>();
            ModList.get().getModFiles().stream()
                .sorted(Comparator.comparing(info -> info.getFile().getId()))
                .forEach(info -> list.add(info.getFile().getContents()));
            jars = list;
        }
        return jars;
    }

    static boolean exists(final String path) {
        return jars().stream().anyMatch(jar -> jar.containsFile(path));
    }

    static byte @Nullable [] read(final String path) {
        for (JarContents jar : jars()) {
            JarResource resource = jar.get(path);
            if (resource != null) {
                try {
                    return resource.readAllBytes();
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

    static void visit(final String folder, final Predicate<String> path, final BiConsumer<String, String> textConsumer) {
        for (JarContents jar : jars()) {
            jar.visitContent(folder, (name, resource) -> {
                if (path.test(name)) {
                    try {
                        textConsumer.accept(name, new String(resource.readAllBytes(), StandardCharsets.UTF_8));
                    } catch (IOException e) {
                        ModdedTrees.LOGGER.warn("Cannot read {}", name, e);
                    }
                }
            });
        }
    }
}
