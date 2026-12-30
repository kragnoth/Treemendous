package com.kragnoth.treemendous.compat.trees;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;
import net.minecraft.util.FastColor;
import org.jspecify.annotations.Nullable;

/**
 * Draws a wood's twigs: a stem in its bark colours, with clusters cut from its own leaves. The same method as
 * tools/art/gen_branches.py, which made the twigs of our woods and vanilla's.
 */
public final class TwigPainter {
    public static final int SIZE = 16;
    private static final Set<String> CONIFERS = Set.of("spruce", "pine", "fir", "cedar", "cypress", "redwood", "hemlock", "larch", "yew", "sequoia", "sugi", "juniper");
    private static final Set<String> DROOPING = Set.of("willow", "weeping", "wisteria");

    private enum Shape {
        BROAD(new int[][] {{8, 15, 8, 14, 7, 13, 7, 12, 7, 11, 8, 10, 8, 9, 8, 8, 9, 7, 9, 6}, {7, 12, 6, 11, 5, 10, 4, 9},
            {8, 10, 9, 10, 10, 9, 11, 9, 12, 8}, {8, 8, 7, 7, 6, 6, 6, 5}},
            new double[][] {{3, 8.5, 3.2}, {12, 7.5, 3.4}, {6, 4, 3.2}, {10.5, 3, 3.1}, {8, 8, 2.4}, {5, 12, 1.9}, {10.5, 11.5, 2.0}}),
        CONIFER(new int[][] {{8, 15, 8, 14, 8, 13, 8, 12, 8, 11, 8, 10, 8, 9, 8, 8, 8, 7, 8, 6, 8, 5}, {8, 12, 7, 11, 6, 11, 5, 10},
            {8, 11, 9, 10, 10, 10, 11, 9}, {8, 8, 7, 7, 6, 7}, {8, 7, 9, 6, 10, 6}},
            new double[][] {{4, 11, 2.7}, {12, 10.5, 2.8}, {8, 2.5, 2.0}, {5.5, 7, 2.4}, {10.5, 6, 2.5}, {8, 9.5, 2.3}}),
        DROOP(new int[][] {{8, 15, 8, 14, 7, 13, 7, 12, 7, 11, 6, 10, 6, 9, 6, 8, 6, 7, 6, 6, 5, 5, 5, 4}, {7, 12, 8, 11, 9, 10, 9, 9, 10, 8, 10, 7, 10, 6},
            {7, 13, 5, 12, 4, 11, 3, 10, 3, 9}},
            new double[][] {{5, 2.5, 2.1}, {5.5, 6, 2.1}, {10, 4.5, 2.2}, {10, 8, 2.1}, {3, 8.5, 2.1}, {3, 11.5, 1.5}, {7, 10, 1.7}, {12, 6, 1.3}});

        /** Pixels of each stem, as x, y, x, y... */
        final int[][] stems;
        /** Leaf clusters: centre and radius. */
        final double[][] clusters;

        Shape(final int[][] stems, final double[][] clusters) {
            this.stems = stems;
            this.clusters = clusters;
        }
    }

    /** One image, row by row. */
    public record Image(int width, int height, int[] argb) {
        /** The pixel at a spot on a 16x16 grid laid over this image, so packs of any resolution work. */
        int at(final int x, final int y) {
            return this.argb[y * this.height / SIZE * this.width + x * this.width / SIZE];
        }
    }

    /** Leaves as the game draws them, tinted layers apart from the rest (flowers, berries, pre-coloured leaves). */
    public record Foliage(Image image, boolean tinted) {}

    /** The stem with everything untinted, and the leaves the game tints. No pixel is in both, so they never flicker. */
    public record Twig(int[] stem, int[] foliage) {}

    private TwigPainter() {}

    public static Twig paint(final String wood, final @Nullable Image bark, final List<Foliage> leaves) {
        List<String> words = Arrays.asList(wood.split("[_/]"));
        Shape shape = words.stream().anyMatch(DROOPING::contains) ? Shape.DROOP : words.stream().anyMatch(CONIFERS::contains) ? Shape.CONIFER : Shape.BROAD;
        Random random = new Random(wood.hashCode());
        int[] stem = new int[SIZE * SIZE];
        int[] foliage = new int[SIZE * SIZE];
        boolean flip = random.nextBoolean();

        int dark = 0xFF4A3A28;
        int light = 0xFF6B5539;
        if (bark != null) {
            int[] palette = Arrays.stream(bark.argb).filter(c -> FastColor.ARGB32.alpha(c) > 127).distinct().boxed()
                .sorted(Comparator.comparingDouble(TwigPainter::luminance)).mapToInt(Integer::intValue).toArray();
            if (palette.length > 0) {
                dark = FastColor.ARGB32.opaque(palette[palette.length * 2 / 5]);
                light = FastColor.ARGB32.opaque(palette[palette.length * 3 / 4]);
            }
        }
        for (int i = 0; i < shape.stems.length; i++) {
            int[] line = shape.stems[i];
            for (int j = 0; j < line.length; j += 2) {
                stem[line[j + 1] * SIZE + mirror(line[j], flip)] = light;
                if (i == 0 && j < 10) { // the foot of the main stem is two pixels wide
                    stem[line[j + 1] * SIZE + mirror(Math.min(15, line[j] + 1), flip)] = dark;
                }
            }
        }
        int offsetX = random.nextInt(SIZE);
        int offsetY = random.nextInt(SIZE);
        for (double[] cluster : shape.clusters) {
            for (int x = 0; x < SIZE; x++) {
                for (int y = 0; y < SIZE; y++) {
                    double distance = Math.hypot(mirror(x, flip) - cluster[0], y - cluster[1]);
                    if (distance < cluster[2] + random.nextDouble() * 0.7 - 0.35) {
                        leaf(leaves, (x + offsetX) % SIZE, (y + offsetY) % SIZE, y * SIZE + x, stem, foliage);
                    }
                }
            }
        }
        return new Twig(stem, foliage);
    }

    /** Untinted layers (blossom, berries) lie on top of tinted ones. */
    private static void leaf(final List<Foliage> leaves, final int x, final int y, final int pixel, final int[] stem, final int[] foliage) {
        for (boolean tinted : new boolean[] {false, true}) {
            for (Foliage layer : leaves) {
                int color = layer.image.at(x, y);
                if (layer.tinted == tinted && FastColor.ARGB32.alpha(color) > 127) {
                    (tinted ? foliage : stem)[pixel] = FastColor.ARGB32.opaque(color);
                    (tinted ? stem : foliage)[pixel] = 0;
                    return;
                }
            }
        }
    }

    private static int mirror(final int x, final boolean flip) {
        return flip ? SIZE - 1 - x : x;
    }

    private static double luminance(final int c) {
        return 0.299 * FastColor.ARGB32.red(c) + 0.587 * FastColor.ARGB32.green(c) + 0.114 * FastColor.ARGB32.blue(c);
    }
}
