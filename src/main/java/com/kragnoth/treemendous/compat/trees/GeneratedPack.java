package com.kragnoth.treemendous.compat.trees;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kragnoth.treemendous.Config;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.registry.BranchSet;
import com.kragnoth.treemendous.registry.WoodSet;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.AddPackFindersEvent;
import org.jspecify.annotations.Nullable;

/**
 * The models, names, loot, recipes and tags of the blocks in {@link ModdedTrees}, made in memory by rewriting the files
 * of our oak branches. Nothing is copied from the other mods: models point at their textures, and twigs are drawn while
 * textures load (client/ModdedTwigSprites). Sits below all other packs, so any pack can override these files.
 */
public final class GeneratedPack implements PackResources {
    private static final String NS = Treemendous.MOD_ID;
    private static final String ASSETS = "assets/" + NS + "/";
    private static final String DATA = "data/" + NS + "/";
    private static final Map<PackType, Map<String, byte[]>> CACHE = new TreeMap<>();

    private final PackLocationInfo location;
    private final PackType type;
    private final Map<String, byte[]> files;

    private GeneratedPack(final PackLocationInfo location, final PackType type, final Map<String, byte[]> files) {
        this.location = location;
        this.type = type;
        this.files = files;
    }

    static void addPacks(final AddPackFindersEvent event) {
        PackType type = event.getPackType();
        if (!BranchSet.MODDED.isEmpty()) {
            add(event, "generated", "Treemendous: other mods' trees", Pack.Position.BOTTOM, () -> files(type));
        }
        if (type == PackType.SERVER_DATA) {
            add(event, "config", "Treemendous: config", Pack.Position.TOP, GeneratedPack::configFiles);
        }
    }

    /**
     * Our woods' normal doors are hidden from recipe viewers because the vanilla original stands for them. Tags cannot
     * read the config, so while a set of designs is off this takes its doors out of that tag again. Made anew on every reload.
     */
    private static Map<String, byte[]> configFiles() {
        JsonArray shown = new JsonArray();
        for (WoodSet wood : WoodSet.ALL) {
            if (!Config.DOOR_STYLES.get()) {
                shown.add(id(wood.door.get()).toString());
            }
            if (!Config.TRAPDOOR_STYLES.get()) {
                shown.add(id(wood.trapdoor.get()).toString());
            }
        }
        Map<String, byte[]> files = new TreeMap<>();
        if (!shown.isEmpty()) {
            JsonObject tag = new JsonObject();
            tag.add("values", new JsonArray());
            tag.add("remove", shown);
            put(files, "data/c/tags/item/hidden_from_recipe_viewers.json", tag);
        }
        return files;
    }

    private static void add(final AddPackFindersEvent event, final String name, final String description, final Pack.Position position,
        final Supplier<Map<String, byte[]>> files) {
        PackType type = event.getPackType();
        Component title = Component.literal(description);
        PackLocationInfo location = new PackLocationInfo(NS + "_" + name, title, PackSource.BUILT_IN, Optional.empty());
        Pack.ResourcesSupplier supplier = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(final PackLocationInfo info) {
                return new GeneratedPack(info, type, files.get());
            }

            @Override
            public PackResources openFull(final PackLocationInfo info, final Pack.Metadata metadata) {
                return new GeneratedPack(info, type, files.get());
            }
        };
        Pack.Metadata metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), List.of());
        PackSelectionConfig selection = new PackSelectionConfig(true, position, false);
        event.addRepositorySource(packs -> packs.accept(new Pack(location, supplier, metadata, selection)));
    }

    /** All files of the pack by path. Made once: the blocks never change while the game runs. */
    public static Map<String, byte[]> files(final PackType type) {
        synchronized (CACHE) {
            return CACHE.computeIfAbsent(type, t -> {
                Map<String, byte[]> files = new TreeMap<>();
                if (t == PackType.CLIENT_RESOURCES) {
                    assets(files);
                } else {
                    data(files);
                }
                return files;
            });
        }
    }

    // ---------------------------------------------------------------------------------------------- content

    private static Identifier id(final Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }

    /** One of our oak files with some names swapped. */
    private static void rewrite(final Map<String, byte[]> files, final String template, final String target, final String... swaps) {
        String text = ModFiles.readText(template);
        if (text == null) {
            throw new IllegalStateException("Treemendous is missing its own file " + template);
        }
        for (int i = 0; i < swaps.length; i += 2) {
            text = text.replace(swaps[i], swaps[i + 1]);
        }
        files.put(target, text.getBytes(StandardCharsets.UTF_8));
    }

    private static void put(final Map<String, byte[]> files, final String path, final JsonElement json) {
        files.put(path, json.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isNew(final Block block) {
        return ModdedTrees.BLOCKS.containsKey(id(block));
    }

    private static void assets(final Map<String, byte[]> files) {
        ModelLooks looks = new ModelLooks(ModFiles::readJson);
        JsonObject names = new JsonObject();
        for (BranchSet set : BranchSet.MODDED) {
            Identifier log = id(set.log.get());
            Identifier leaves = id(set.leaves.get());
            String bark = looks.bark(log).toString();
            Block branch = set.branch.get();
            if (isNew(branch)) {
                String path = id(branch).getPath();
                branchModels(files, "oak_branch", path, bark);
                rewrite(files, ASSETS + "blockstates/oak_branch.json", ASSETS + "blockstates/" + path + ".json", NS + ":block/oak_branch", NS + ":block/" + path);
                rewrite(files, ASSETS + "items/oak_branch.json", ASSETS + "items/" + path + ".json", NS + ":block/oak_branch", NS + ":block/" + path);
                names.addProperty(branch.getDescriptionId(), title(ModdedTrees.wood(log, "log")) + " Branch");
            }

            Block leafy = set.leafyBranch.get();
            String path = id(leafy).getPath();
            String model = looks.model(leaves).toString();
            branchModels(files, "oak_thin_branch", path, bark);
            rewrite(files, ASSETS + "blockstates/oak_leafy_branch.json", ASSETS + "blockstates/" + path + ".json",
                NS + ":block/oak_thin_branch", NS + ":block/" + path, "minecraft:block/oak_leaves", model);
            JsonElement item = ModFiles.readJson("assets/" + leaves.getNamespace() + "/items/" + leaves.getPath() + ".json");
            if (item == null) {
                item = JsonParser.parseString("{\"model\":{\"type\":\"minecraft:model\",\"model\":\"" + model + "\"}}");
            }
            put(files, ASSETS + "items/" + path + ".json", item);
            names.addProperty(leafy.getDescriptionId(), title(set.name) + " Leafy Branch");

            Block twigs = set.twigs.get();
            if (isNew(twigs) && !files.containsKey(ASSETS + "blockstates/" + id(twigs).getPath() + ".json")) {
                String twigPath = id(twigs).getPath();
                for (String folder : new String[] {"models/block/", "models/item/", "blockstates/", "items/"}) {
                    rewrite(files, ASSETS + folder + "oak_twigs.json", ASSETS + folder + twigPath + ".json",
                        NS + ":block/oak_twigs", NS + ":block/" + twigPath, NS + ":item/oak_twigs", NS + ":item/" + twigPath,
                        "-12012264", Integer.toString(itemTint(item)));
                }
                names.addProperty(twigs.getDescriptionId(), title(set.name) + " Twigs");
            }
        }
        put(files, ASSETS + "lang/en_us.json", names);
    }

    private static void branchModels(final Map<String, byte[]> files, final String template, final String path, final String bark) {
        for (String part : new String[] {"_straight", "_arm", "_cap"}) {
            rewrite(files, ASSETS + "models/block/" + template + part + ".json", ASSETS + "models/block/" + path + part + ".json", "minecraft:block/oak_log", bark);
        }
    }

    /** The colour the leaves' own item is tinted with, white if it is not. */
    private static int itemTint(final JsonElement item) {
        if (item instanceof JsonObject object && object.get("model") instanceof JsonObject model && model.get("tints") instanceof JsonArray tints
            && !tints.isEmpty() && tints.get(0) instanceof JsonObject tint) {
            JsonElement value = tint.has("value") ? tint.get("value") : tint.get("default");
            if (value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                return value.getAsInt();
            }
        }
        return -1;
    }

    private static String title(final String wood) {
        return Arrays.stream(wood.split("_")).map(word -> word.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + word.substring(1)).collect(Collectors.joining(" "));
    }

    private static void data(final Map<String, byte[]> files) {
        Tags tags = new Tags();
        JsonObject compostables = new JsonObject();
        Set<Block> done = new HashSet<>();
        for (BranchSet set : BranchSet.MODDED) {
            Identifier log = id(set.log.get());
            Identifier leaves = id(set.leaves.get());
            Identifier branch = id(set.branch.get());
            if (isNew(set.branch.get()) && done.add(set.branch.get())) {
                rewrite(files, DATA + "loot_table/blocks/oak_branch.json", loot(branch), "minecraft:oak_log", log.toString());
                rewrite(files, DATA + "recipe/oak_branch.json", recipe(branch), "minecraft:oak_log", log.toString(), NS + ":oak_branch", branch.toString());
                tagBranch(tags, branch, log);
            }
            Identifier leafy = id(set.leafyBranch.get());
            rewrite(files, DATA + "loot_table/blocks/oak_leafy_branch.json", loot(leafy), "minecraft:oak_log", log.toString());
            rewrite(files, DATA + "recipe/oak_leafy_branch.json", recipe(leafy), NS + ":oak_branch", branch.toString(),
                "minecraft:oak_leaves", leaves.toString(), NS + ":oak_leafy_branch", leafy.toString());
            tagBranch(tags, leafy, log);
            tags.add("timber", "passable", leafy);
            tags.add(NS, "leafy_branches", leafy); // deliberately not in #minecraft:leaves, see BranchBlock.LEAFY_BRANCHES

            Identifier twigs = id(set.twigs.get());
            if (isNew(set.twigs.get()) && done.add(set.twigs.get())) {
                rewrite(files, DATA + "loot_table/blocks/oak_twigs.json", loot(twigs), NS + ":blocks/oak_twigs", NS + ":blocks/" + twigs.getPath(),
                    NS + ":oak_twigs", twigs.toString());
                for (String tag : new String[] {"mineable/hoe", "sword_efficient", "replaceable_by_trees"}) {
                    tags.add("minecraft", tag, twigs);
                }
                tags.add("timber", "passable", twigs); // else the branch above them counts as another tree's trunk
                compostables.add(twigs.toString(), JsonParser.parseString("{\"chance\":0.3}"));
            }
        }
        tags.values.forEach((path, ids) -> {
            JsonArray values = new JsonArray();
            ids.forEach(values::add);
            JsonObject tag = new JsonObject();
            tag.add("values", values);
            put(files, path, tag);
        });
        JsonObject compost = new JsonObject();
        compost.add("values", compostables);
        put(files, "data/neoforge/data_maps/item/compostables.json", compost);
    }

    private static String loot(final Identifier block) {
        return DATA + "loot_table/blocks/" + block.getPath() + ".json";
    }

    private static String recipe(final Identifier block) {
        return DATA + "recipe/" + block.getPath() + ".json";
    }

    private static void tagBranch(final Tags tags, final Identifier branch, final Identifier log) {
        tags.add(NS, "branches", branch); // which is in #minecraft:logs
        tags.add("timber", "branches", branch);
        // the wood's own tag too, for tree fellers that go by it
        String woodTag = ModdedTrees.wood(log, "log") + "_logs";
        if (!Identifier.DEFAULT_NAMESPACE.equals(log.getNamespace()) && ModFiles.exists("data/" + log.getNamespace() + "/tags/block/" + woodTag + ".json")) {
            tags.add(log.getNamespace(), woodTag, branch);
        }
    }

    /** Block tags by file path. */
    private static final class Tags {
        final Map<String, Set<String>> values = new TreeMap<>();

        void add(final String namespace, final String tag, final Identifier block) {
            this.values.computeIfAbsent("data/" + namespace + "/tags/block/" + tag + ".json", path -> new java.util.TreeSet<>()).add(block.toString());
        }
    }

    // ---------------------------------------------------------------------------------------------- pack

    private static IoSupplier<InputStream> supply(final byte[] bytes) {
        return () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public @Nullable IoSupplier<InputStream> getRootResource(final String... path) {
        return null;
    }

    @Override
    public @Nullable IoSupplier<InputStream> getResource(final PackType packType, final Identifier id) {
        byte[] bytes = packType == this.type ? this.files.get(packType.getDirectory() + "/" + id.getNamespace() + "/" + id.getPath()) : null;
        return bytes == null ? null : supply(bytes);
    }

    @Override
    public void listResources(final PackType packType, final String namespace, final String directory, final ResourceOutput output) {
        if (packType != this.type) {
            return;
        }
        String root = packType.getDirectory() + "/" + namespace + "/";
        this.files.forEach((path, bytes) -> {
            if (path.startsWith(root + directory + "/")) {
                output.accept(Identifier.fromNamespaceAndPath(namespace, path.substring(root.length())), supply(bytes));
            }
        });
    }

    @Override
    public Set<String> getNamespaces(final PackType packType) {
        return packType != this.type ? Set.of() : this.files.keySet().stream().map(path -> path.split("/")[1]).collect(Collectors.toSet());
    }

    @Override
    public <T> @Nullable T getMetadataSection(final MetadataSectionType<T> section) {
        return null;
    }

    @Override
    public PackLocationInfo location() {
        return this.location;
    }

    @Override
    public void close() {}
}
