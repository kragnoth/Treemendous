package com.kragnoth.treemendous.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.SpriteResourceLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

/**
 * Atlas source that redraws each design's textures in every wood's plank colours, from whatever resource packs are
 * active. Hinges, handles and panes keep their colours. No recoloured art ships with the mod.
 * Sprite ids: {@code treemendous:<folder>/styled/<wood>/<texture name>}. tools/recolor_preview.py is the same algorithm.
 *
 * @param designs textures to redraw, each with the planks they were drawn in
 * @param woods wood name to its planks texture
 */
public record WoodStyleSprites(List<Design> designs, Map<String, ResourceLocation> woods) implements SpriteSource {
    public record Design(ResourceLocation planks, List<ResourceLocation> textures) {
        static final Codec<Design> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.fieldOf("planks").forGetter(Design::planks),
            ResourceLocation.CODEC.listOf().fieldOf("textures").forGetter(Design::textures)
        ).apply(i, Design::new));
    }

    public static final MapCodec<WoodStyleSprites> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
        Design.CODEC.listOf().fieldOf("designs").forGetter(WoodStyleSprites::designs),
        Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).fieldOf("woods").forGetter(WoodStyleSprites::woods)
    ).apply(i, WoodStyleSprites::new));

    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int RAMP = 8;

    /** Set when the type is registered. */
    static SpriteSourceType type;

    @Override
    public SpriteSourceType type() {
        return type;
    }

    @Override
    public void run(final ResourceManager resources, final Output output) {
        Map<String, Supplier<Pixels>> palettes = new HashMap<>();
        this.woods.forEach((wood, planks) -> palettes.put(wood, Suppliers.memoize(() -> Pixels.load(resources, planks))));
        for (Design design : this.designs) {
            Supplier<Pixels> from = Suppliers.memoize(() -> Pixels.load(resources, design.planks));
            for (ResourceLocation texture : design.textures) {
                Supplier<Pixels> image = Suppliers.memoize(() -> Pixels.load(resources, texture));
                this.woods.forEach((wood, planks) -> {
                    if (planks.equals(design.planks)) {
                        return; // the original already exists
                    }
                    String path = texture.getPath();
                    int slash = path.indexOf('/');
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath("treemendous", path.substring(0, slash) + "/styled/" + wood + path.substring(slash));
                    output.add(id, new StyledSprite(id, image, from, palettes.get(wood)));
                });
            }
        }
    }

    private record StyledSprite(ResourceLocation id, Supplier<Pixels> image, Supplier<Pixels> from, Supplier<Pixels> to) implements SpriteSupplier {
        @Override
        public @Nullable SpriteContents apply(final SpriteResourceLoader loader) {
            Pixels source = this.image.get();
            Pixels fromPlanks = this.from.get();
            Pixels toPlanks = this.to.get();
            if (source == null || fromPlanks == null || toPlanks == null) {
                return null; // already logged; the game shows the missing texture
            }
            int[] pixels = recolor(source.argb, fromPlanks.argb, toPlanks.argb);
            NativeImage result = new NativeImage(source.width, source.height, false);
            for (int i = 0; i < pixels.length; i++) {
                result.setPixelRGBA(i % source.width, i / source.width, FastColor.ABGR32.fromArgb32(pixels[i]));
            }
            return new SpriteContents(this.id, new FrameSize(source.width, source.height), result, ResourceMetadata.EMPTY);
        }
    }

    /** The first frame of a texture; animated pack textures are used as stills. */
    private record Pixels(int width, int height, int[] argb) {
        static @Nullable Pixels load(final ResourceManager resources, final ResourceLocation texture) {
            ResourceLocation file = TEXTURE_ID_CONVERTER.idToFile(texture);
            Optional<Resource> resource = resources.getResource(file);
            if (resource.isEmpty()) {
                LOGGER.warn("Cannot restyle missing texture {}", file);
                return null;
            }
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                int width = image.getWidth();
                int height = Math.min(image.getHeight(), width);
                int[] argb = new int[width * height];
                for (int i = 0; i < argb.length; i++) {
                    argb[i] = FastColor.ABGR32.fromArgb32(image.getPixelRGBA(i % width, i / width));
                }
                return new Pixels(width, height, argb);
            } catch (IOException e) {
                LOGGER.error("Cannot restyle unreadable texture {}", file, e);
                return null;
            }
        }
    }

    // ---- recolouring

    static int[] recolor(final int[] source, final int[] fromPlanks, final int[] toPlanks) {
        boolean[] wood = woodMask(source, fromPlanks);
        float[] tones = new float[source.length];
        int count = 0;
        for (int i = 0; i < source.length; i++) {
            if (wood[i]) {
                tones[count++] = luminance(source[i]);
            }
        }
        int[] out = source.clone();
        if (count == 0) {
            return out;
        }
        Arrays.sort(tones, 0, count);
        float low = tones[(int) (0.02F * (count - 1))];
        float span = Math.max(1.0F, tones[(int) (0.98F * (count - 1))] - low);
        float[][] ramp = ramp(toPlanks);
        for (int i = 0; i < source.length; i++) {
            if (wood[i]) {
                out[i] = shade(ramp, (luminance(source[i]) - low) / span, FastColor.ARGB32.alpha(source[i]));
            }
        }
        return out;
    }

    /** Which pixels are wood, judged only against the design's own planks so it holds for any resource pack. */
    private static boolean[] woodMask(final int[] source, final int[] planks) {
        float r = 0.0F;
        float g = 0.0F;
        float b = 0.0F;
        float darkest = 255.0F;
        float lightest = 0.0F;
        for (int c : planks) {
            r += FastColor.ARGB32.red(c);
            g += FastColor.ARGB32.green(c);
            b += FastColor.ARGB32.blue(c);
            darkest = Math.min(darkest, luminance(c));
            lightest = Math.max(lightest, luminance(c));
        }
        float woodHue = hue(r, g, b);
        float woodSaturation = saturation(r, g, b);
        boolean[] wood = new boolean[source.length];
        for (int i = 0; i < source.length; i++) {
            int c = source[i];
            if (FastColor.ARGB32.alpha(c) < 10) {
                continue;
            }
            float l = luminance(c);
            float s = saturation(FastColor.ARGB32.red(c), FastColor.ARGB32.green(c), FastColor.ARGB32.blue(c));
            float hueGap = Math.abs(Mth.wrapDegrees(hue(FastColor.ARGB32.red(c), FastColor.ARGB32.green(c), FastColor.ARGB32.blue(c)) - woodHue));
            boolean fitting;
            if (woodSaturation < 0.15F) {
                fitting = l < 0.62F * darkest; // near-white wood: the fittings are the dark parts
            } else {
                boolean metal = s < 0.45F * woodSaturation && l > 30.0F && (l < lightest * 1.05F || s < 0.12F);
                boolean pane = l > lightest * 1.12F && s < 0.62F * woodSaturation;
                boolean otherColour = hueGap > 32.0F && s > 0.25F && l > 30.0F;
                boolean brass = l > lightest * 1.45F && hueGap > 9.0F;
                fitting = metal || pane || otherColour || brass;
            }
            wood[i] = !fitting;
        }
        return wood;
    }

    /** The planks' colours from dark to light, averaged into equal steps. */
    private static float[][] ramp(final int[] planks) {
        int[] sorted = Arrays.stream(planks).boxed()
            .sorted((a, b) -> Float.compare(luminance(a), luminance(b))).mapToInt(Integer::intValue).toArray();
        float[][] ramp = new float[RAMP][3];
        for (int step = 0; step < RAMP; step++) {
            int start = step * sorted.length / RAMP;
            int end = (step + 1) * sorted.length / RAMP;
            for (int i = start; i < end; i++) {
                ramp[step][0] += FastColor.ARGB32.red(sorted[i]) / (float) (end - start);
                ramp[step][1] += FastColor.ARGB32.green(sorted[i]) / (float) (end - start);
                ramp[step][2] += FastColor.ARGB32.blue(sorted[i]) / (float) (end - start);
            }
        }
        return ramp;
    }

    private static int shade(final float[][] ramp, final float tone, final int alpha) {
        int last = ramp.length - 1;
        int[] rgb = new int[3];
        for (int c = 0; c < 3; c++) {
            float v;
            if (tone <= 0.0F) {
                v = ramp[0][c] * (1.0F + Math.max(tone, -1.0F) * 0.45F) * 0.92F;
            } else if (tone >= 1.0F) {
                v = ramp[last][c] + (255.0F - ramp[last][c]) * Math.min(tone - 1.0F, 1.0F) * 0.4F;
            } else {
                int step = Math.min((int) (tone * last), last - 1);
                v = Mth.lerp(tone * last - step, ramp[step][c], ramp[step + 1][c]);
            }
            rgb[c] = Mth.clamp((int) v, 0, 255);
        }
        return FastColor.ARGB32.color(alpha, rgb[0], rgb[1], rgb[2]);
    }

    private static float luminance(final int c) {
        return 0.299F * FastColor.ARGB32.red(c) + 0.587F * FastColor.ARGB32.green(c) + 0.114F * FastColor.ARGB32.blue(c);
    }

    private static float saturation(final float r, final float g, final float b) {
        float max = Math.max(r, Math.max(g, b));
        return max <= 0.0F ? 0.0F : (max - Math.min(r, Math.min(g, b))) / max;
    }

    private static float hue(final float r, final float g, final float b) {
        float max = Math.max(r, Math.max(g, b));
        float range = max - Math.min(r, Math.min(g, b));
        if (range <= 0.0F) {
            return 0.0F;
        }
        if (max == r) {
            return 60.0F * (g - b) / range;
        }
        return max == g ? 60.0F * (b - r) / range + 120.0F : 60.0F * (r - g) / range + 240.0F;
    }
}
