package com.kragnoth.treemendous.client;

import com.google.common.base.Suppliers;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.kragnoth.treemendous.Treemendous;
import com.kragnoth.treemendous.compat.trees.ModelLooks;
import com.kragnoth.treemendous.compat.trees.TwigPainter;
import com.kragnoth.treemendous.registry.BranchSet;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.MapCodec;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.block.Block;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Atlas source that draws the twigs of other mods' woods from those mods' own bark and leaves, using whatever resource
 * packs are active. None of that art ships with this mod. Sprites: {@code <twigs block>} for the stem and
 * {@code <twigs block>_foliage} for the part the game tints.
 */
public record ModdedTwigSprites() implements SpriteSource {
    public static final MapCodec<ModdedTwigSprites> CODEC = MapCodec.unit(new ModdedTwigSprites());
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Set when the type is registered. */
    static SpriteSourceType type;

    @Override
    public SpriteSourceType type() {
        return type;
    }

    @Override
    public void run(final ResourceManager resources, final Output output) {
        ModelLooks looks = new ModelLooks(path -> readJson(resources, path));
        Set<Block> done = new HashSet<>();
        for (BranchSet set : BranchSet.MODDED) {
            ResourceLocation twigs = BuiltInRegistries.BLOCK.getKey(set.twigs.get());
            if (twigs.getPath().indexOf('/') < 0 || !done.add(set.twigs.get())) {
                continue; // vanilla's leaves already have twigs
            }
            Supplier<TwigPainter.Twig> twig = Suppliers.memoize(() -> paint(resources, looks, set));
            ResourceLocation stem = twigs.withPrefix("block/");
            ResourceLocation foliage = stem.withSuffix("_foliage");
            output.add(stem, loader -> sprite(stem, twig.get().stem()));
            output.add(foliage, loader -> sprite(foliage, twig.get().foliage()));
        }
    }

    private static TwigPainter.Twig paint(final ResourceManager resources, final ModelLooks looks, final BranchSet set) {
        List<TwigPainter.Foliage> leaves = new ArrayList<>();
        for (ModelLooks.Layer layer : looks.leaves(BuiltInRegistries.BLOCK.getKey(set.leaves.get()))) {
            TwigPainter.Image image = readImage(resources, layer.texture());
            if (image != null) {
                leaves.add(new TwigPainter.Foliage(image, layer.tinted()));
            }
        }
        return TwigPainter.paint(set.name, readImage(resources, looks.bark(BuiltInRegistries.BLOCK.getKey(set.log.get()))), leaves);
    }

    private static SpriteContents sprite(final ResourceLocation id, final int[] pixels) {
        NativeImage image = new NativeImage(TwigPainter.SIZE, TwigPainter.SIZE, false);
        for (int i = 0; i < pixels.length; i++) {
            image.setPixelRGBA(i % TwigPainter.SIZE, i / TwigPainter.SIZE, FastColor.ABGR32.fromArgb32(pixels[i]));
        }
        return new SpriteContents(id, new FrameSize(TwigPainter.SIZE, TwigPainter.SIZE), image, ResourceMetadata.EMPTY);
    }

    /** @param path as in a pack, {@code assets/<namespace>/<path>} */
    private static @Nullable JsonElement readJson(final ResourceManager resources, final String path) {
        String[] parts = path.split("/", 3);
        Optional<Resource> resource = resources.getResource(ResourceLocation.fromNamespaceAndPath(parts[1], parts[2]));
        if (resource.isEmpty()) {
            return null;
        }
        try (Reader reader = resource.get().openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot read {}", path, e);
            return null;
        }
    }

    /** The first frame of a texture. */
    private static TwigPainter.@Nullable Image readImage(final ResourceManager resources, final ResourceLocation texture) {
        ResourceLocation file = TEXTURE_ID_CONVERTER.idToFile(texture);
        Optional<Resource> resource = resources.getResource(file);
        if (resource.isEmpty()) {
            LOGGER.warn("Cannot draw twigs from missing texture {}", file);
            return null;
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            int width = image.getWidth();
            int height = Math.min(image.getHeight(), width);
            int[] argb = new int[width * height];
            for (int i = 0; i < argb.length; i++) {
                argb[i] = FastColor.ABGR32.fromArgb32(image.getPixelRGBA(i % width, i / width));
            }
            return new TwigPainter.Image(width, height, argb);
        } catch (IOException e) {
            LOGGER.error("Cannot draw twigs from unreadable texture {}", file, e);
            return null;
        }
    }
}
