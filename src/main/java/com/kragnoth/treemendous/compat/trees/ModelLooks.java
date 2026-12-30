package com.kragnoth.treemendous.compat.trees;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

/**
 * Works out which textures another mod's log and leaves are drawn with by following their block state and model files.
 *
 * @param files reads a file by its path in a pack ({@code assets/...}); a mod jar or the active resource packs
 */
public record ModelLooks(Function<String, @Nullable JsonElement> files) {
    private static final int MAX_PARENTS = 16;

    /** A texture of a leaves block, and whether the game tints it. */
    public record Layer(ResourceLocation texture, boolean tinted) {}

    private static String path(final ResourceLocation id, final String folder) {
        return "assets/" + id.getNamespace() + "/" + folder + "/" + id.getPath() + ".json";
    }

    private @Nullable JsonObject object(final String path) {
        return this.files.apply(path) instanceof JsonObject object ? object : null;
    }

    /** The first model the block state file names, or the usual place if there is none. */
    public ResourceLocation model(final ResourceLocation block) {
        JsonObject state = this.object(path(block, "blockstates"));
        String model = state == null ? null : firstModel(state);
        ResourceLocation id = model == null ? null : ResourceLocation.tryParse(model);
        return id != null ? id : block.withPrefix("block/");
    }

    private static @Nullable String firstModel(final JsonElement json) {
        if (json instanceof JsonObject object) {
            if (object.get("model") instanceof JsonElement model && model.isJsonPrimitive()) {
                return model.getAsString();
            }
            for (JsonElement child : object.asMap().values()) {
                String found = firstModel(child);
                if (found != null) {
                    return found;
                }
            }
        } else if (json instanceof JsonArray array) {
            for (JsonElement child : array) {
                String found = firstModel(child);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    /** The bark, i.e. the side of a log standing on its own. */
    public ResourceLocation bark(final ResourceLocation log) {
        // a model named like the block is its plain look; the first state can be a special one (a quarter of a 2x2 trunk)
        ResourceLocation plain = log.withPrefix("block/");
        Map<String, String> textures = this.textures(this.object(path(plain, "models")) != null ? plain : this.model(log));
        for (String key : new String[] {"side", "all", "bark", "texture", "particle"}) {
            ResourceLocation texture = resolve(textures, key);
            if (texture != null) {
                return texture;
            }
        }
        return plain;
    }

    /** Every texture on the faces of a leaves block, in the order the model draws them. */
    public List<Layer> leaves(final ResourceLocation leaves) {
        ResourceLocation model = this.model(leaves);
        Map<String, String> textures = this.textures(model);
        Map<ResourceLocation, Boolean> layers = new LinkedHashMap<>();
        JsonArray elements = this.elements(model);
        if (elements != null) {
            for (JsonElement element : elements) {
                if (element instanceof JsonObject object && object.get("faces") instanceof JsonObject faces) {
                    for (JsonElement face : faces.asMap().values()) {
                        if (face instanceof JsonObject side && side.has("texture")) {
                            ResourceLocation texture = resolve(textures, side.get("texture").getAsString());
                            if (texture != null) {
                                layers.merge(texture, side.has("tintindex") && side.get("tintindex").getAsInt() >= 0, Boolean::logicalOr);
                            }
                        }
                    }
                }
            }
        }
        if (layers.isEmpty()) {
            ResourceLocation texture = resolve(textures, textures.containsKey("all") ? "all" : "particle");
            layers.put(texture != null ? texture : leaves.withPrefix("block/"), true);
        }
        List<Layer> list = new ArrayList<>();
        layers.forEach((texture, tinted) -> list.add(new Layer(texture, tinted)));
        return list;
    }

    private Map<String, String> textures(final ResourceLocation model) {
        Map<String, String> textures = new HashMap<>();
        for (JsonObject json : this.chain(model)) {
            if (json.get("textures") instanceof JsonObject object) {
                object.asMap().forEach((key, value) -> {
                    JsonElement sprite = value instanceof JsonObject material ? material.get("sprite") : value;
                    if (sprite != null && sprite.isJsonPrimitive()) {
                        textures.putIfAbsent(key, sprite.getAsString());
                    }
                });
            }
        }
        return textures;
    }

    private @Nullable JsonArray elements(final ResourceLocation model) {
        for (JsonObject json : this.chain(model)) {
            if (json.get("elements") instanceof JsonArray elements) {
                return elements;
            }
        }
        return null;
    }

    /** The model, then its parent, and so on. */
    private List<JsonObject> chain(final ResourceLocation model) {
        List<JsonObject> chain = new ArrayList<>();
        ResourceLocation at = model;
        while (at != null && chain.size() < MAX_PARENTS) {
            JsonObject json = this.object(path(at, "models"));
            if (json == null) {
                break;
            }
            chain.add(json);
            at = json.has("parent") ? ResourceLocation.tryParse(json.get("parent").getAsString()) : null;
        }
        return chain;
    }

    private static @Nullable ResourceLocation resolve(final Map<String, String> textures, final String key) {
        String at = key.startsWith("#") ? key : "#" + key;
        for (int i = 0; i < MAX_PARENTS && at != null && at.startsWith("#"); i++) {
            at = textures.get(at.substring(1));
        }
        return at == null || at.startsWith("#") ? null : ResourceLocation.tryParse(at);
    }
}
