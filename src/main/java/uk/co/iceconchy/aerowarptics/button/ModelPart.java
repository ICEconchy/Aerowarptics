package uk.co.iceconchy.aerowarptics.button;

import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/**
 * One box of an artist's model, in pixels, in the frame it was drawn in, optionally turned about the x axis
 * through a pivot - which is how both button pedestals tilt their heads.
 *
 * <p>It is what the pedestals' hit boxes and outlines are made from. A block's shape can only be built of upright
 * boxes, so a tilted part becomes thin upright slices that follow its slope ({@link #slices}); the outline, drawn
 * by hand, follows the tilted edges themselves.
 *
 * @param angle degrees about the x axis through {@code pivot}, turned as a block model turns an element
 */
public record ModelPart(double[] from, double[] to, double[] pivot, double angle) {

    private static final double[] NO_PIVOT = {8.0D, 8.0D, 8.0D};

    /** A box that is not turned. */
    public static ModelPart upright(double x0, double y0, double z0, double x1, double y1, double z1) {
        return new ModelPart(new double[]{x0, y0, z0}, new double[]{x1, y1, z1}, NO_PIVOT, 0.0D);
    }

    /** A box turned {@code angle} degrees about the x axis through {@code pivot}. */
    public static ModelPart tilted(double[] from, double[] to, double[] pivot, double angle) {
        return new ModelPart(from, to, pivot, angle);
    }

    /** The eight corners, turned: corner {@code i} takes x, y and z from {@code to} where bits 0, 1 and 2 are set. */
    public double[][] corners() {
        double[][] corners = new double[8][];
        for (int i = 0; i < 8; i++) {
            double[] corner = {
                    (i & 1) == 0 ? from[0] : to[0],
                    (i & 2) == 0 ? from[1] : to[1],
                    (i & 4) == 0 ? from[2] : to[2]};
            corners[i] = angle == 0.0D ? corner : CoverGeometry.turn(corner, pivot, angle);
        }
        return corners;
    }

    /**
     * The part as upright slices along z, each as tall as the turned box is across that slice, so no slice stands
     * more than {@code depth} times the slope proud of the part.
     *
     * @param clamp whether to cut the slices to the block's own space - not for a part that is meant to stand
     *              out of it, such as a lifted cover
     */
    public VoxelShape slices(double depth, boolean clamp) {
        double[][] corners = corners();
        double near = Double.MAX_VALUE;
        double far = -Double.MAX_VALUE;
        for (double[] c : corners) {
            near = Math.min(near, c[2]);
            far = Math.max(far, c[2]);
        }
        if (angle == 0.0D) {
            return box(from[0], from[1], from[2], to[0], to[1], to[2], clamp);
        }
        // The part's outline in the y-z plane: the four corners at x = from, in order round the quad.
        double[][] quad = {corners[0], corners[2], corners[6], corners[4]};
        int count = Math.max(1, (int) Math.ceil((far - near) / depth - 1.0e-9D));
        double step = (far - near) / count;
        VoxelShape shape = Shapes.empty();
        for (int i = 0; i < count; i++) {
            double z0 = near + step * i;
            double z1 = i == count - 1 ? far : z0 + step;
            double[] span = heightSpan(quad, z0, z1);
            shape = Shapes.or(shape, box(from[0], span[0], z0, to[0], span[1], z1, clamp));
        }
        return shape;
    }

    /** The lowest and highest the quad reaches between depths {@code z0} and {@code z1}. */
    private static double[] heightSpan(double[][] quad, double z0, double z1) {
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (int i = 0; i < quad.length; i++) {
            double[] a = quad[i];
            double[] b = quad[(i + 1) % quad.length];
            if (a[2] >= z0 && a[2] <= z1) {
                low = Math.min(low, a[1]);
                high = Math.max(high, a[1]);
            }
            for (double plane : new double[]{z0, z1}) {
                double dz = b[2] - a[2];
                if (Math.abs(dz) < 1.0e-12D) {
                    continue;
                }
                double t = (plane - a[2]) / dz;
                if (t >= 0.0D && t <= 1.0D) {
                    double y = a[1] + (b[1] - a[1]) * t;
                    low = Math.min(low, y);
                    high = Math.max(high, y);
                }
            }
        }
        return new double[]{low, high};
    }

    private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1, boolean clamp) {
        if (clamp) {
            x0 = clamp(x0);
            y0 = clamp(y0);
            z0 = clamp(z0);
            x1 = clamp(x1);
            y1 = clamp(y1);
            z1 = clamp(z1);
        }
        if (x1 - x0 < 1.0e-6D || y1 - y0 < 1.0e-6D || z1 - z0 < 1.0e-6D) {
            return Shapes.empty();
        }
        return Shapes.box(x0 / 16.0D, y0 / 16.0D, z0 / 16.0D, x1 / 16.0D, y1 / 16.0D, z1 / 16.0D);
    }

    private static double clamp(double v) {
        return Math.max(0.0D, Math.min(16.0D, v));
    }

    /** Every part as slices {@code depth} pixels deep, together. */
    public static VoxelShape shapeOf(List<ModelPart> parts, double depth, boolean clamp) {
        VoxelShape shape = Shapes.empty();
        for (ModelPart part : parts) {
            shape = Shapes.or(shape, part.slices(depth, clamp));
        }
        return shape.optimize();
    }
}
