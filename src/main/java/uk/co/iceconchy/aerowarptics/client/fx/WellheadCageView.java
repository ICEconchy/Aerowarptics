package uk.co.iceconchy.aerowarptics.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.AeroWarptics;
import uk.co.iceconchy.aerowarptics.collapse.CradleRing;
import uk.co.iceconchy.aerowarptics.registry.AWItems;
import uk.co.iceconchy.aerowarptics.registry.AWParticles;
import uk.co.iceconchy.aerowarptics.stabiliser.SpatialStabiliserBlock;
import uk.co.iceconchy.aerowarptics.wellhead.RiftCollarBlockEntity;
import uk.co.iceconchy.aerowarptics.wellhead.WellheadCage;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A Rift Wellhead's cage, made visible: motes drawn into the frame from every Spatial Stabiliser it counts while it
 * turns, and - only while a player holds a stabiliser - where the rest of its cage should go.
 *
 * <p>Two things, drawn in two manners on purpose. The <b>pull</b> is the cradle's ({@link CradleLinks}): no line, no
 * edge, a few motes drifting in along a line nobody can see, so a stabiliser at work looks it and one a block out of
 * reach or switched off plainly does not. Its motes are the violet the tear burns with and come brighter as the well
 * strains, and a soft glow breathes on each counted stabiliser's cap. Bolder than the cradle's, because this is
 * machinery being kept running and has to read at a glance (the first, cradle-faint version was found only by
 * looking from a block away at night). They fade while the collar turns too slowly to damp, since the cage does
 * nothing then.
 *
 * <p>The <b>guide</b> is instructions, the Berth's and the plotter dock's kind: boxes in {@link LightStrokes}' four
 * layers, edged dark and faintly through terrain, to be found at noon. Teal where a stabiliser should be set down -
 * {@link WellheadCage#suggest} fills the cage's shortfall and balances it round whatever already stands there - with
 * a faint line down to the ground under a place in the air, and amber round any stabiliser in reach that is switched
 * off, which counts for nothing until it is given a signal. Nothing is drawn once the cage is full, and nothing at all
 * unless a stabiliser is in hand: a working well is not a diagram.
 *
 * <p>{@code wellheadCageMotes} and {@code wellheadCageGuide} in the client config turn each off.
 */
@EventBusSubscriber(modid = AeroWarptics.MODID, value = Dist.CLIENT)
public final class WellheadCageView {

    /** Ticks between looks round the cage, and while a stabiliser is in hand, so a guide follows building at once. */
    private static final int SURVEY_INTERVAL = 20;
    private static final int GUIDING_SURVEY_INTERVAL = 5;
    private static final int SEEN_GRACE_TICKS = 2;
    /** Further off than this a mote is too small to be worth drawing. */
    private static final double MOTES_WITHIN = 48.0D;
    /** How near the fissure a player holding a stabiliser has to be to be shown where it goes. */
    private static final double GUIDE_WITHIN = 40.0D;
    /** How far down a line is drawn from a place in the air to the ground under it. */
    private static final int MOST_DROP = 16;

    /** The violet a tear burns with, and that light at its hottest. */
    private static final int TEAR = 0x9A5CF0;
    private static final int TEAR_HOT = 0xF0E0FF;
    /** The guide: teal where a stabiliser goes, amber round one switched off - the dock guide's two. */
    private static final int PLACE = 0x38E0C8;
    private static final int SWITCH_ON = 0xF0A83C;
    private static final int DARK = 0x0A0812;

    /**
     * Bolder than a cradle's: the cradle is a relic and its pull is meant to be found only by looking, but a
     * wellhead's cage is machinery a player is keeping running, and "is it working" has to read at a glance.
     */
    private static final double MOTE = 3.6D;
    private static final double HALO = 10.0D;
    private static final double WISP = 0.45D;
    private static final double BODY_ALPHA = 0.85D;
    private static final double HALO_ALPHA = 0.4D;
    /** Blocks between the motes on a line, and how much faster than a cradle's they drift. */
    private static final double SPACING = 0.9D;
    private static final double PACE = 1.6D;
    /** The glow sat on top of a working stabiliser: its radius in blocks, and its bright core's. */
    private static final double CROWN = 0.6D;
    private static final double CROWN_CORE = 0.14D;
    /** How far a guide's box stands in from its block, so it reads as a place rather than a block's outline. */
    private static final double INSET = 0.08D;

    private static final Map<RiftCollarBlockEntity, Watch> LIVE = new WeakHashMap<>();

    private static final class Watch {
        long seenAt;
        int surveyIn;
        boolean surveyed;
        List<int[]> stabilisers = List.of();
        List<int[]> off = List.of();
        List<int[]> places = List.of();
        int[] drops = new int[0];
        double shown;
        double lastShown;
        double guide;
        double lastGuide;
    }

    private record Drawn(RiftCollarBlockEntity collar, Watch watch) {
    }

    private WellheadCageView() {
    }

    /** From the collar's client tick. */
    public static void tick(RiftCollarBlockEntity collar) {
        if (!(collar.getLevel() instanceof ClientLevel level)) {
            return;
        }
        boolean motes = AWConfig.WELLHEAD_CAGE_MOTES.get();
        boolean guides = AWConfig.WELLHEAD_CAGE_GUIDE.get();
        if ((!motes && !guides) || !collar.isFormed()) {
            LIVE.remove(collar);
            return;
        }
        Watch watch = LIVE.computeIfAbsent(collar, key -> new Watch());
        watch.seenAt = level.getGameTime();
        BlockPos centre = collar.centre();
        boolean holding = guides && holdingStabiliser(centre);

        if (--watch.surveyIn <= 0) {
            watch.surveyIn = holding ? GUIDING_SURVEY_INTERVAL : SURVEY_INTERVAL;
            survey(level, collar, watch, centre, holding, motes);
        }
        watch.lastShown = watch.shown;
        watch.shown = CradleRing.shown(watch.shown, motes && collar.steadying());
        watch.lastGuide = watch.guide;
        watch.guide = CradleRing.shown(watch.guide, holding && (!watch.places.isEmpty() || !watch.off.isEmpty()));
    }

    private static void survey(ClientLevel level, RiftCollarBlockEntity collar, Watch watch, BlockPos centre,
                               boolean holding, boolean motes) {
        int reach = collar.stabiliserReach();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        List<int[]> stabilisers = CradleRing.stabilisers(reach, (dx, dy, dz) ->
                SpatialStabiliserBlock.switchedOn(level.getBlockState(at.setWithOffset(centre, dx, dy, dz))));
        if (watch.surveyed && motes && collar.steadying()) {
            for (int[] offset : stabilisers) {
                if (!CradleRing.holds(watch.stabilisers, offset)) {
                    joined(level, Vec3.atCenterOf(centre).add(offset[0], offset[1] + WellheadCage.STABILISER_TOP, offset[2]));
                }
            }
        }
        watch.stabilisers = stabilisers;
        watch.surveyed = true;
        if (!holding || collar.stabilisersNeeded() <= stabilisers.size()) {
            watch.off = List.of();
            watch.places = List.of();
            watch.drops = new int[0];
            return;
        }
        // Switched-off stabilisers already stand where the player meant one: the guide asks for them to be switched
        // on, and plans the rest of the cage as though they were.
        watch.off = CradleRing.stabilisers(reach, (dx, dy, dz) -> {
            BlockState state = level.getBlockState(at.setWithOffset(centre, dx, dy, dz));
            return state.getBlock() instanceof SpatialStabiliserBlock && !SpatialStabiliserBlock.switchedOn(state);
        });
        List<int[]> standing = new ArrayList<>(stabilisers);
        standing.addAll(watch.off);
        List<int[]> places = WellheadCage.suggest(collar.radius(), reach, collar.stabilisersNeeded(), standing,
                (dx, dy, dz) -> {
                    BlockState state = level.getBlockState(at.setWithOffset(centre, dx, dy, dz));
                    return state.canBeReplaced() && !(state.getBlock() instanceof SpatialStabiliserBlock);
                });
        int[] drops = new int[places.size()];
        for (int i = 0; i < places.size(); i++) {
            int[] place = places.get(i);
            int drop = 0;
            while (drop < MOST_DROP && level.getBlockState(
                    at.setWithOffset(centre, place[0], place[1] - drop - 1, place[2])).canBeReplaced()) {
                drop++;
            }
            drops[i] = drop;
        }
        watch.places = places;
        watch.drops = drops;
    }

    private static boolean holdingStabiliser(BlockPos centre) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || Vec3.atCenterOf(centre).distanceToSqr(player.position()) > GUIDE_WITHIN * GUIDE_WITHIN) {
            return false;
        }
        return player.getMainHandItem().is(AWItems.SPATIAL_STABILISER.get())
                || player.getOffhandItem().is(AWItems.SPATIAL_STABILISER.get());
    }

    /** A few sparks off a stabiliser the cage has just taken in. */
    private static void joined(ClientLevel level, Vec3 at) {
        RandomSource random = level.random;
        int sparks = (int) Math.round(4.0D * AWConfig.PARTICLE_DENSITY.get());
        for (int spark = 0; spark < sparks; spark++) {
            level.addParticle(AWParticles.RIFT_SPARK.get(), at.x, at.y, at.z, (random.nextDouble() - 0.5D) * 0.08D,
                    0.03D + random.nextDouble() * 0.05D, (random.nextDouble() - 0.5D) * 0.08D);
        }
    }

    // ------------------------------------------------------------------ drawing

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // Under a shader pack this is drawn once the pack has finished the frame - see AfterShaders.
        if (AfterShaders.defer(event)) {
            return;
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || LIVE.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.level instanceof ClientLevel level)) {
            LIVE.clear();
            return;
        }
        long gameTime = level.getGameTime();
        Vec3 eye = event.getCamera().getPosition();
        List<Drawn> pulls = new ArrayList<>();
        List<Drawn> guides = new ArrayList<>();
        Iterator<Map.Entry<RiftCollarBlockEntity, Watch>> entries = LIVE.entrySet().iterator();
        while (entries.hasNext()) {
            Map.Entry<RiftCollarBlockEntity, Watch> entry = entries.next();
            RiftCollarBlockEntity collar = entry.getKey();
            Watch watch = entry.getValue();
            if (collar == null || collar.isRemoved() || collar.getLevel() != level || !collar.isFormed()
                    || Math.abs(gameTime - watch.seenAt) > SEEN_GRACE_TICKS) {
                entries.remove();
                continue;
            }
            double away = Vec3.atCenterOf(collar.centre()).distanceToSqr(eye);
            if (!watch.stabilisers.isEmpty() && (watch.shown > 0.0D || watch.lastShown > 0.0D)
                    && away < MOTES_WITHIN * MOTES_WITHIN) {
                pulls.add(new Drawn(collar, watch));
            }
            if ((watch.guide > 0.0D || watch.lastGuide > 0.0D) && (!watch.places.isEmpty() || !watch.off.isEmpty())) {
                guides.add(new Drawn(collar, watch));
            }
        }
        if (pulls.isEmpty() && guides.isEmpty()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = gameTime + partialTick;
        Matrix4f matrix = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = AfterShaders.buffers();
        for (LightStrokes.Layer layer : LightStrokes.Layer.values()) {
            boolean motesHere = layer == LightStrokes.Layer.BODY || layer == LightStrokes.Layer.GLOW;
            if (guides.isEmpty() && !motesHere) {
                continue;
            }
            LightStrokes.Pen pen = LightStrokes.open(buffers, layer, matrix, eye);
            for (Drawn each : guides) {
                guide(pen, each, Mth.lerp(partialTick, each.watch().lastGuide, each.watch().guide), time);
            }
            if (motesHere) {
                for (Drawn each : pulls) {
                    pull(pen, each, Mth.lerp(partialTick, each.watch().lastShown, each.watch().shown), time);
                }
            }
            LightStrokes.close(buffers, pen);
        }
    }

    /** Every counted stabiliser's motes, drifting in to the frame's face. */
    private static void pull(LightStrokes.Pen pen, Drawn drawn, double shown, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        int radius = collar.radius();
        Vec3 base = Vec3.atCenterOf(collar.centre());
        // A harder-worked cage is a brighter one: the strain the stabilisers are holding back shows in them.
        double heat = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        double brightness = shown * (0.75D + 0.5D * heat);
        boolean glow = pen.layer == LightStrokes.Layer.GLOW;
        int colour = LightStrokes.mix(TEAR, TEAR_HOT, 0.2D + 0.4D * heat);
        List<int[]> stabilisers = drawn.watch().stabilisers;
        for (int line = 0; line < stabilisers.size(); line++) {
            double[] from = WellheadCage.stabiliserEnd(stabilisers.get(line));
            // A slow glow on the stabiliser's cap, out of step with its neighbours: this one is at work.
            double pulse = 0.7D + 0.3D * Math.sin(time * 0.15D + line * 2.1D);
            Vec3 cap = world(base, from).add(0.0D, 0.05D, 0.0D);
            if (glow) {
                LightStrokes.disc(pen, cap, 0.0D, CROWN, LightStrokes.argb(colour, 0.55D * pulse * brightness),
                        LightStrokes.argb(colour, 0.0D));
            } else {
                LightStrokes.disc(pen, cap, 0.0D, CROWN_CORE, LightStrokes.argb(TEAR_HOT, Math.min(1.0D, 0.8D * pulse * brightness)),
                        LightStrokes.argb(colour, 0.0D));
            }
            double[] to = WellheadCage.hold(from, radius);
            double length = WellheadCage.length(from, radius);
            if (length < 0.2D) {
                continue;
            }
            int motes = Math.max(2, (int) Math.round(length / SPACING));
            for (int mote = 0; mote < motes; mote++) {
                double t = CradleRing.drift(time * PACE, length, line, mote, motes);
                double strength = CradleRing.drawn(t) * brightness;
                if (strength <= 0.004D) {
                    continue;
                }
                double turn = CradleRing.turn(line, mote);
                double back = Math.max(0.0D, t - (glow ? WISP * 0.4D : WISP) / Math.max(0.1D, length));
                Vec3 head = world(base, CradleRing.mote(from, to, t, 0.0D, turn));
                Vec3 tail = world(base, CradleRing.mote(from, to, back, 0.0D, turn));
                double across = LightStrokes.width(pen, head, glow ? HALO : MOTE);
                if (glow) {
                    LightStrokes.stroke(pen, tail, head, across * 0.5D, across, LightStrokes.argb(colour, 0.0D),
                            LightStrokes.argb(colour, HALO_ALPHA * strength));
                } else {
                    LightStrokes.stroke(pen, tail, head, across * 0.25D, across, LightStrokes.argb(colour, 0.0D),
                            LightStrokes.argb(colour, BODY_ALPHA * Math.min(1.0D, strength)));
                }
            }
        }
    }

    /** The guide's boxes: teal where a stabiliser goes, amber round one switched off. */
    private static void guide(LightStrokes.Pen pen, Drawn drawn, double shown, double time) {
        if (shown <= 0.0D) {
            return;
        }
        BlockPos centre = drawn.collar().centre();
        Watch watch = drawn.watch();
        // A slow breath, so a place reads as asking for something rather than as a part of the build.
        double breath = 0.8D + 0.2D * Math.sin(time * 0.12D);
        for (int i = 0; i < watch.places.size(); i++) {
            int[] place = watch.places.get(i);
            BlockPos at = centre.offset(place[0], place[1], place[2]);
            box(pen, at, PLACE, shown * breath);
            int drop = i < watch.drops.length ? watch.drops[i] : 0;
            if (drop > 0) {
                Vec3 top = new Vec3(at.getX() + 0.5D, at.getY() + INSET, at.getZ() + 0.5D);
                Vec3 ground = new Vec3(at.getX() + 0.5D, at.getY() - drop, at.getZ() + 0.5D);
                line(pen, top, ground, PLACE, shown * 0.45D);
            }
        }
        for (int[] offset : watch.off) {
            box(pen, centre.offset(offset[0], offset[1], offset[2]), SWITCH_ON, shown * breath);
        }
    }

    private static void box(LightStrokes.Pen pen, BlockPos at, int colour, double alpha) {
        double x0 = at.getX() + INSET;
        double y0 = at.getY() + INSET;
        double z0 = at.getZ() + INSET;
        double x1 = at.getX() + 1.0D - INSET;
        double y1 = at.getY() + 1.0D - INSET;
        double z1 = at.getZ() + 1.0D - INSET;
        Vec3[] floor = {new Vec3(x0, y0, z0), new Vec3(x1, y0, z0), new Vec3(x1, y0, z1), new Vec3(x0, y0, z1)};
        Vec3[] roof = {new Vec3(x0, y1, z0), new Vec3(x1, y1, z0), new Vec3(x1, y1, z1), new Vec3(x0, y1, z1)};
        for (int corner = 0; corner < 4; corner++) {
            int next = (corner + 1) % 4;
            line(pen, floor[corner], floor[next], colour, alpha);
            line(pen, roof[corner], roof[next], colour, alpha);
            line(pen, floor[corner], roof[corner], colour, alpha);
        }
    }

    /** One edge in whichever of the four layers is open. */
    private static void line(LightStrokes.Pen pen, Vec3 a, Vec3 b, int colour, double alpha) {
        switch (pen.layer) {
            case THROUGH -> LightStrokes.stroke(pen, a, b, 1.5D, LightStrokes.argb(colour, 0.3D * alpha));
            case SHADE -> LightStrokes.stroke(pen, a, b, 4.5D, LightStrokes.argb(DARK, 0.5D * alpha));
            case BODY -> LightStrokes.stroke(pen, a, b, 2.5D, LightStrokes.argb(colour, 0.95D * alpha));
            case GLOW -> LightStrokes.stroke(pen, a, b, 4.0D, LightStrokes.argb(colour, 0.25D * alpha));
        }
    }

    private static Vec3 world(Vec3 base, double[] point) {
        return base.add(point[0], point[1], point[2]);
    }
}
