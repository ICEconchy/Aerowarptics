package uk.co.iceconchy.aerowarptics.client.fx;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.AeroWarptics;
import uk.co.iceconchy.aerowarptics.plotter.PlotGeometry;
import uk.co.iceconchy.aerowarptics.registry.AWParticles;
import uk.co.iceconchy.aerowarptics.registry.AWSounds;
import uk.co.iceconchy.aerowarptics.wellhead.RiftCollarBlockEntity;
import uk.co.iceconchy.aerowarptics.wellhead.WellheadReactor;
import uk.co.iceconchy.aerowarptics.wellhead.WellheadWorks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A formed Rift Wellhead at work, made visible: the agitator its shaft turns round the tear, what it is fed falling
 * into the tear, the essence pooling on the chamber floor and streaming out to the piped taps, the glass glowing and
 * arcs jumping as it strains, and the alarm running round its edges at critical. What moves and how is
 * {@link WellheadWorks}'s arithmetic; this is the drawing.
 *
 * <h2>Why it draws so early</h2>
 * Everything inside the frame is behind Warp Glass, and glass writes depth. Under Sodium the glass's tripwire layer is
 * drawn with the translucent terrain, so anything drawn after that - a block entity renderer's translucent batch, the
 * rift light after the particles, a particle - is thrown away wherever the glass stands in front of it: the tear itself
 * vanished that way (seen in game, 2026-11-22). So the inside is drawn at {@code AFTER_BLOCK_ENTITIES}, into a buffer
 * of this class's own that is finished there and then, ahead of every translucent layer, and the glass blends over it.
 * Under a shader pack the solid parts still go then - they are ordinary render types a pack draws - and the light
 * waits for {@link AfterShaders}, which replays this stage against the depth from before the glass. Only the alarm, which runs round the outside, is drawn late.
 *
 * <p>Bold on purpose, as {@link WellheadCageView} learned: a well is machinery a player keeps running, and whether it
 * is working has to read at noon from across a field. Light is laid over a solid or dark part, never alone.
 *
 * <p>{@code wellheadWorks} in the client config turns all of it off.
 */
@EventBusSubscriber(modid = AeroWarptics.MODID, value = Dist.CLIENT)
public final class WellheadWorksView {

    private static final int SEEN_GRACE_TICKS = 2;
    /** Further off than this nothing here is drawn. */
    private static final double DRAWN_WITHIN = 96.0D;
    /** Ticks an arc stands, and ticks a fed block's flash in the tear lasts. */
    private static final int ARC_TICKS = 5;
    private static final int FLASH_TICKS = 8;
    /** Ticks between looks for pipes on the taps. */
    private static final int SURVEY_INTERVAL = 20;

    private static final ResourceLocation CASING = AeroWarptics.id("block/rift_casing");
    private static final ResourceLocation BRASS = ResourceLocation.fromNamespaceAndPath("create", "block/brass_casing");
    private static final ResourceLocation ESSENCE = AeroWarptics.id("block/rift_essence_still");

    private static final int TEAR_HOT = 0xF0E0FF;
    private static final int ESSENCE_GLOW = 0xC27BFF;
    private static final int DARK = 0x0A0812;

    /** How far a glow laid on a block's face stands off it. Drawn with no depth test - see {@link #faceSeen}. */
    private static final double DECAL = 0.01D;

    /** Never so dark inside the frame that the agitator is a silhouette: the tear lights it. */
    private static final int LEAST_BLOCK_LIGHT = 10;

    private static final Map<RiftCollarBlockEntity, Watch> LIVE = new WeakHashMap<>();

    /** The buffer the inside is drawn into and finished in, ahead of the translucent terrain. */
    private static MultiBufferSource.BufferSource inside;

    private static final class Watch {
        long seenAt;
        final double[] angles = new double[3];
        final double[] lastAngles = new double[3];
        final List<Arc> arcs = new ArrayList<>();
        final List<Long> flashes = new ArrayList<>();
        List<Direction> taps = List.of();
        int surveyIn;
    }

    /** An arc from the tear to a point on the chamber's inner edges, as an offset from the tear. */
    private record Arc(double x, double y, double z, int seed, long born) {
    }

    private record Drawn(RiftCollarBlockEntity collar, Watch watch) {
    }

    private WellheadWorksView() {
    }

    // ------------------------------------------------------------------ ticking

    /** From the collar's client tick. */
    public static void tick(RiftCollarBlockEntity collar) {
        if (!(collar.getLevel() instanceof ClientLevel level)) {
            return;
        }
        if (!AWConfig.WELLHEAD_WORKS.get() || !collar.isFormed()) {
            LIVE.remove(collar);
            collar.falling().clear();
            return;
        }
        Watch watch = LIVE.computeIfAbsent(collar, key -> new Watch());
        long now = level.getGameTime();
        watch.seenAt = now;
        int radius = collar.radius();
        BlockPos centre = collar.centre();
        Vec3 middle = Vec3.atCenterOf(centre);
        RandomSource random = level.random;
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);

        // The agitator: each ring stepped on its own, so a change of speed never snaps one.
        for (int ring = 0; ring < watch.angles.length; ring++) {
            watch.lastAngles[ring] = watch.angles[ring];
            watch.angles[ring] = WellheadWorks.step(watch.angles[ring], collar.getSpeed() * WellheadWorks.ratio(ring));
        }

        // A fed block reaching the tear goes out in a flash.
        Iterator<RiftCollarBlockEntity.Fed> falling = collar.falling().iterator();
        while (falling.hasNext()) {
            RiftCollarBlockEntity.Fed fed = falling.next();
            if (now - fed.started() >= WellheadWorks.FALL_TICKS) {
                falling.remove();
                watch.flashes.add(now);
                level.playLocalSound(middle.x, middle.y, middle.z, AWSounds.SUNDERER_SWALLOW.get(), SoundSource.BLOCKS,
                        0.35F, 1.5F + random.nextFloat() * 0.3F, false);
            }
        }
        watch.flashes.removeIf(at -> now - at > FLASH_TICKS);

        // Arcs from the tear to the frame, more and heavier as it strains.
        watch.arcs.removeIf(arc -> now - arc.born() > ARC_TICKS);
        double rate = WellheadWorks.arcsPerSecond(strain) / 20.0D;
        if (rate > 0.0D && random.nextDouble() < rate) {
            double chamber = WellheadWorks.chamber(radius);
            double[] at = new double[3];
            int along = random.nextInt(3);
            for (int axis = 0; axis < 3; axis++) {
                at[axis] = axis == along ? (random.nextDouble() * 2.0D - 1.0D) * chamber
                        : (random.nextBoolean() ? chamber : -chamber);
            }
            watch.arcs.add(new Arc(at[0], at[1], at[2], random.nextInt(), now));
            if (random.nextInt(3) == 0) {
                level.playLocalSound(middle.x, middle.y, middle.z, AWSounds.COLLAPSE_ARC.get(), SoundSource.BLOCKS,
                        0.3F, 1.2F + random.nextFloat() * 0.4F, false);
            }
        }

        // A tearing well spits sparks out of its hatch - outside the glass, so particles will do.
        double spit = Mth.clamp((strain - WellheadReactor.TEARING + 0.05D) / 0.3D, 0.0D, 1.0D);
        if (spit > 0.0D && random.nextDouble() < spit * 0.8D * AWConfig.PARTICLE_DENSITY.get()) {
            Vec3 hatch = middle.add(0.0D, radius + 0.6D, 0.0D);
            level.addParticle(AWParticles.RIFT_SPARK.get(), hatch.x + (random.nextDouble() - 0.5D) * 0.4D, hatch.y,
                    hatch.z + (random.nextDouble() - 0.5D) * 0.4D, (random.nextDouble() - 0.5D) * 0.08D,
                    0.08D + random.nextDouble() * 0.12D, (random.nextDouble() - 0.5D) * 0.08D);
        }

        // Which taps have a pipe or a tank on them, for the streams.
        if (--watch.surveyIn <= 0) {
            watch.surveyIn = SURVEY_INTERVAL;
            List<Direction> taps = new ArrayList<>();
            for (Direction side : Direction.values()) {
                if (side == Direction.UP || side == collar.side()) {
                    continue;
                }
                BlockPos out = centre.relative(side, radius + 1);
                if (com.simibubi.create.content.fluids.FluidPropagator.getPipe(level, out) != null
                        || com.simibubi.create.content.fluids.FluidPropagator.hasFluidCapability(level, out,
                        side.getOpposite())) {
                    taps.add(side);
                }
            }
            watch.taps = taps;
        }
    }

    /**
     * How much bigger or smaller than its gape a harnessed tear is drawn at this moment: a slow breath, and a
     * tremble on top as its well strains. One when the works are switched off or no well is found.
     */
    public static double tearScale(ClientLevel level, BlockPos collarPos, double time) {
        if (collarPos == null
                || !(level.getBlockEntity(collarPos) instanceof RiftCollarBlockEntity collar) || !collar.isFormed()) {
            return 1.0D;
        }
        double size = WellheadWorks.tearSize(collar.radius());
        if (!AWConfig.WELLHEAD_WORKS.get()) {
            return size;
        }
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        // Two unrelated sines, so the tremble never settles into a beat - a conjured tear's, scaled by strain.
        double tremble = Math.sin(time * 0.9D) * 0.6D + Math.sin(time * 2.3D + 1.7D) * 0.4D;
        return WellheadWorks.tearScale(collar.radius(),
                WellheadWorks.breath(time) * (1.0D + WellheadWorks.tremble(strain) * tremble));
    }

    // ------------------------------------------------------------------ drawing

    /**
     * After the rifts at the same stage: the tear's face is solid and the light here writes no depth, so drawn first
     * it would be painted over wherever the face stands in front. Under a pack {@link AfterShaders}' list keeps the
     * same order.
     */
    @SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.LOW)
    public static void onRenderLevel(RenderLevelStageEvent event) {
        // Under a shader pack the light is drawn once the pack has finished the frame - see AfterShaders.
        if (AfterShaders.defer(event)) {
            return;
        }
        RenderLevelStageEvent.Stage stage = event.getStage();
        boolean early = stage == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
        boolean outside = stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES;
        if ((!early && !outside) || LIVE.isEmpty()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (!(minecraft.level instanceof ClientLevel level)) {
            LIVE.clear();
            return;
        }
        long gameTime = level.getGameTime();
        Vec3 eye = event.getCamera().getPosition();
        List<Drawn> drawn = new ArrayList<>();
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
            BlockPos centre = collar.centre();
            if (Vec3.atCenterOf(centre).distanceToSqr(eye) > DRAWN_WITHIN * DRAWN_WITHIN
                    || !event.getFrustum().isVisible(new AABB(centre).inflate(collar.radius() + 1.0D))) {
                continue;
            }
            drawn.add(new Drawn(collar, watch));
        }
        if (drawn.isEmpty()) {
            return;
        }
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double time = gameTime + partialTick;

        // Under a pack this stage comes twice: in the pack's frame, where the solid parts go, and again in
        // AfterShaders' replay, against the depth from before the glass, where the light goes.
        if (early && !AfterShaders.replaying()) {
            solids(event, level, drawn, eye, partialTick, time);
        }
        if (early && (!AfterShaders.drawsLate() || AfterShaders.replaying())) {
            light(event, drawn, eye, time, true);
        }
        if (outside) {
            light(event, drawn, eye, time, false);
        }
    }

    // ------------------------------------------------------------------ the solid parts

    /** The agitator, what is falling in, and the pool - drawn and finished here, ahead of the glass. */
    private static void solids(RenderLevelStageEvent event, ClientLevel level, List<Drawn> drawn, Vec3 eye,
                               float partialTick, double time) {
        if (inside == null) {
            inside = MultiBufferSource.immediate(new ByteBufferBuilder(1 << 18));
        }
        Minecraft minecraft = Minecraft.getInstance();
        java.util.function.Function<ResourceLocation, TextureAtlasSprite> atlas = minecraft.getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite casing = atlas.apply(CASING);
        TextureAtlasSprite brass = atlas.apply(BRASS);
        TextureAtlasSprite essence = atlas.apply(ESSENCE);
        PoseStack ms = event.getPoseStack();

        VertexConsumer metal = inside.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for (Drawn each : drawn) {
            RiftCollarBlockEntity collar = each.collar();
            BlockPos centre = collar.centre();
            int light = innerLight(level, centre);
            ms.pushPose();
            ms.translate(centre.getX() + 0.5D - eye.x, centre.getY() + 0.5D - eye.y, centre.getZ() + 0.5D - eye.z);
            agitator(metal, ms, collar, each.watch(), partialTick, casing, brass, light);
            ms.popPose();
        }
        inside.endBatch();

        // What is falling in: the item's own models, spinning and shrinking as the tear takes them.
        for (Drawn each : drawn) {
            RiftCollarBlockEntity collar = each.collar();
            BlockPos centre = collar.centre();
            for (RiftCollarBlockEntity.Fed fed : collar.falling()) {
                double t = (time - fed.started()) / WellheadWorks.FALL_TICKS;
                if (t >= 1.0D) {
                    continue;
                }
                double[] at;
                int light;
                if (t < 0.0D) {
                    // Still sinking into the hatch from above, in the world's own light: seen from outside.
                    double s = 1.0D + (time - fed.started()) / WellheadWorks.ENTER_TICKS;
                    if (s < 0.0D) {
                        continue;
                    }
                    at = WellheadWorks.enter(collar.radius(), s);
                    light = LevelRenderer.getLightColor(level, centre.above(collar.radius() + 1));
                } else {
                    at = WellheadWorks.fall(collar.radius(), t, fed.phase());
                    light = LightTexture.FULL_BRIGHT;
                }
                ms.pushPose();
                ms.translate(centre.getX() + 0.5D + at[0] - eye.x, centre.getY() + 0.5D + at[1] - eye.y,
                        centre.getZ() + 0.5D + at[2] - eye.z);
                ms.mulPose(Axis.YP.rotationDegrees((float) (time * 14.0D + fed.phase() * 57.0D)));
                ms.mulPose(Axis.XP.rotationDegrees((float) (Math.max(0.0D, t) * 220.0D)));
                float scale = (float) at[3];
                ms.scale(scale, scale, scale);
                minecraft.getItemRenderer().renderStatic(fed.stack(), ItemDisplayContext.FIXED, light,
                        OverlayTexture.NO_OVERLAY, ms, inside, level, 0);
                ms.popPose();
            }
        }
        inside.endBatch();

        // The pool, last: translucent, so what stands in it shows through.
        VertexConsumer pool = inside.getBuffer(RenderType.entityTranslucent(InventoryMenu.BLOCK_ATLAS));
        for (Drawn each : drawn) {
            RiftCollarBlockEntity collar = each.collar();
            int capacity = collar.tank().getCapacity();
            double full = capacity <= 0 ? 0.0D : collar.tank().getFluidAmount() / (double) capacity;
            double depth = WellheadWorks.depth(collar.radius(), full);
            if (depth <= 0.0D) {
                continue;
            }
            BlockPos centre = collar.centre();
            ms.pushPose();
            ms.translate(centre.getX() + 0.5D - eye.x, centre.getY() + 0.5D - eye.y, centre.getZ() + 0.5D - eye.z);
            double chamber = WellheadWorks.chamber(collar.radius()) - 0.01D;
            double floor = WellheadWorks.floor(collar.radius()) + 0.005D;
            // A slow swell on the surface, so a filling pool is seen to be liquid.
            double surface = floor + depth + 0.015D * Math.sin(time * 0.15D);
            poolBox(pool, ms.last(), (float) -chamber, (float) floor, (float) -chamber, (float) chamber, (float) surface,
                    (float) chamber, essence);
            ms.popPose();
        }
        inside.endBatch();
    }

    /** The light the agitator is drawn in: the world's at the tear, never darker than the tear itself would make it. */
    private static int innerLight(ClientLevel level, BlockPos centre) {
        int packed = LevelRenderer.getLightColor(level, centre);
        return LightTexture.pack(Math.max(LEAST_BLOCK_LIGHT, LightTexture.block(packed)), LightTexture.sky(packed));
    }

    /**
     * The rings, as a gyroscope: the outermost turns on an axle along the collar's own axis - the shaft's, so the
     * shaft is seen to drive it - the next on pins across it, the innermost on pins across that.
     */
    private static void agitator(VertexConsumer metal, PoseStack ms, RiftCollarBlockEntity collar, Watch watch,
                                 float partialTick, TextureAtlasSprite casing, TextureAtlasSprite brass, int light) {
        int radius = collar.radius();
        WellheadWorks.Ring[] rings = WellheadWorks.rings(radius);
        double chamber = WellheadWorks.chamber(radius);
        // Lay the collar's axis along x.
        if (collar.side().getAxis() == Direction.Axis.Z) {
            ms.mulPose(Axis.YP.rotationDegrees(90.0F));
        }
        for (int ring = 0; ring < rings.length; ring++) {
            float angle = (float) lerpAngle(partialTick, watch.lastAngles[ring], watch.angles[ring]);
            WellheadWorks.Ring here = rings[ring];
            float r = (float) here.radius();
            float half = (float) here.half();
            if (ring == 0) {
                ms.mulPose(Axis.XP.rotationDegrees(angle));
                // The axle, out to the collar on one side and the tap opposite on the other.
                float axle = Math.max(0.03F, half * 0.6F);
                box(metal, ms.last(), r, -axle, -axle, (float) chamber, axle, axle, brass, light);
                box(metal, ms.last(), (float) -chamber, -axle, -axle, -r, axle, axle, brass, light);
            } else if (ring == 1) {
                ms.mulPose(Axis.YP.rotationDegrees(angle));
                pins(metal, ms, rings[0], here, Direction.Axis.Y, brass, light);
            } else {
                ms.mulPose(Axis.XP.rotationDegrees(angle));
                pins(metal, ms, rings[1], here, Direction.Axis.X, brass, light);
            }
            ring(metal, ms.last(), r, half, Math.max(16, radius * 12), casing, brass, light);
        }
    }

    private static double lerpAngle(float partialTick, double from, double to) {
        double delta = to - from;
        if (delta > 180.0D) {
            delta -= 360.0D;
        } else if (delta < -180.0D) {
            delta += 360.0D;
        }
        return from + delta * partialTick;
    }

    /** The two pins an inner ring turns on, from it out to the ring holding it, along one axis. */
    private static void pins(VertexConsumer metal, PoseStack ms, WellheadWorks.Ring outer, WellheadWorks.Ring inner,
                             Direction.Axis axis, TextureAtlasSprite brass, int light) {
        float from = (float) (inner.radius() + inner.half() * 0.5D);
        float to = (float) (outer.radius() - outer.half() * 0.5D);
        float pin = (float) Math.max(0.03D, inner.half() * 0.7D);
        if (axis == Direction.Axis.Y) {
            box(metal, ms.last(), -pin, from, -pin, pin, to, pin, brass, light);
            box(metal, ms.last(), -pin, -to, -pin, pin, -from, pin, brass, light);
        } else {
            box(metal, ms.last(), from, -pin, -pin, to, pin, pin, brass, light);
            box(metal, ms.last(), -to, -pin, -pin, -from, pin, pin, brass, light);
        }
    }

    /** A ring in the xy plane: casing round its rim and its hole, brass on its two flat faces. */
    private static void ring(VertexConsumer metal, PoseStack.Pose pose, float radius, float half, int segments,
                             TextureAtlasSprite casing, TextureAtlasSprite brass, int light) {
        float outer = radius + half;
        float inner = radius - half;
        for (int i = 0; i < segments; i++) {
            double a0 = Math.PI * 2.0D * i / segments;
            double a1 = Math.PI * 2.0D * (i + 1) / segments;
            double am = (a0 + a1) * 0.5D;
            float c0 = (float) Math.cos(a0);
            float s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1);
            float s1 = (float) Math.sin(a1);
            float cm = (float) Math.cos(am);
            float sm = (float) Math.sin(am);
            // Rim and hole: casing.
            quad(metal, pose, casing, light, cm, sm, 0.0F,
                    outer * c0, outer * s0, -half, outer * c1, outer * s1, -half,
                    outer * c1, outer * s1, half, outer * c0, outer * s0, half);
            quad(metal, pose, casing, light, -cm, -sm, 0.0F,
                    inner * c0, inner * s0, half, inner * c1, inner * s1, half,
                    inner * c1, inner * s1, -half, inner * c0, inner * s0, -half);
            // The flat faces: brass.
            quad(metal, pose, brass, light, 0.0F, 0.0F, 1.0F,
                    inner * c0, inner * s0, half, outer * c0, outer * s0, half,
                    outer * c1, outer * s1, half, inner * c1, inner * s1, half);
            quad(metal, pose, brass, light, 0.0F, 0.0F, -1.0F,
                    inner * c1, inner * s1, -half, outer * c1, outer * s1, -half,
                    outer * c0, outer * s0, -half, inner * c0, inner * s0, -half);
        }
    }

    /** An axis-aligned box of one sprite. */
    private static void box(VertexConsumer consumer, PoseStack.Pose pose, float x0, float y0, float z0, float x1,
                            float y1, float z1, TextureAtlasSprite sprite, int light) {
        quad(consumer, pose, sprite, light, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(consumer, pose, sprite, light, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
        quad(consumer, pose, sprite, light, 1, 0, 0, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1);
        quad(consumer, pose, sprite, light, -1, 0, 0, x0, y0, z1, x0, y1, z1, x0, y1, z0, x0, y0, z0);
        quad(consumer, pose, sprite, light, 0, 0, 1, x1, y0, z1, x1, y1, z1, x0, y1, z1, x0, y0, z1);
        quad(consumer, pose, sprite, light, 0, 0, -1, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0);
    }

    /** A quad of a whole sprite, lit by the world. */
    private static void quad(VertexConsumer consumer, PoseStack.Pose pose, TextureAtlasSprite sprite, int light,
                             float nx, float ny, float nz, float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3) {
        vertex(consumer, pose, x0, y0, z0, sprite.getU0(), sprite.getV0(), light, nx, ny, nz, 0xFFFFFFFF);
        vertex(consumer, pose, x1, y1, z1, sprite.getU0(), sprite.getV1(), light, nx, ny, nz, 0xFFFFFFFF);
        vertex(consumer, pose, x2, y2, z2, sprite.getU1(), sprite.getV1(), light, nx, ny, nz, 0xFFFFFFFF);
        vertex(consumer, pose, x3, y3, z3, sprite.getU1(), sprite.getV0(), light, nx, ny, nz, 0xFFFFFFFF);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int light, float nx, float ny, float nz, int argb) {
        consumer.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, nx, ny, nz);
    }

    /** The pool: its surface and four sides, glowing - essence lights itself. */
    private static void poolBox(VertexConsumer consumer, PoseStack.Pose pose, float x0, float y0, float z0, float x1,
                                float y1, float z1, TextureAtlasSprite sprite) {
        int light = LightTexture.FULL_BRIGHT;
        int colour = 0xD8FFFFFF;
        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float u1 = sprite.getU1();
        // The sides show as much of the sprite as they are tall, so a shallow pool is not a squashed texture.
        float vSide = sprite.getV(Math.min(1.0F, y1 - y0));
        float v1 = sprite.getV1();
        vertex(consumer, pose, x0, y1, z0, u0, v0, light, 0, 1, 0, colour);
        vertex(consumer, pose, x0, y1, z1, u0, v1, light, 0, 1, 0, colour);
        vertex(consumer, pose, x1, y1, z1, u1, v1, light, 0, 1, 0, colour);
        vertex(consumer, pose, x1, y1, z0, u1, v0, light, 0, 1, 0, colour);
        float[][] sides = {{x0, z0, x1, z0, 0, -1}, {x1, z0, x1, z1, 1, 0}, {x1, z1, x0, z1, 0, 1}, {x0, z1, x0, z0, -1, 0}};
        for (float[] side : sides) {
            vertex(consumer, pose, side[0], y0, side[1], u0, vSide, light, side[4], 0, side[5], colour);
            vertex(consumer, pose, side[0], y1, side[1], u0, v0, light, side[4], 0, side[5], colour);
            vertex(consumer, pose, side[2], y1, side[3], u1, v0, light, side[4], 0, side[5], colour);
            vertex(consumer, pose, side[2], y0, side[3], u1, vSide, light, side[4], 0, side[5], colour);
        }
    }

    // ------------------------------------------------------------------ the light

    /**
     * The light of every well being drawn: inside the frame (the glass's glow, the arcs, the streams, the flash of a
     * fed block) or outside it (the alarm).
     */
    private static void light(RenderLevelStageEvent event, List<Drawn> drawn, Vec3 eye, double time, boolean within) {
        Matrix4f matrix = event.getPoseStack().last().pose();
        MultiBufferSource.BufferSource buffers = AfterShaders.buffers();
        // Outside, the glows laid on the ports and the collar go first, with no depth test - see faceSeen.
        LightStrokes.Layer[] layers = within
                ? new LightStrokes.Layer[]{LightStrokes.Layer.SHADE, LightStrokes.Layer.BODY, LightStrokes.Layer.GLOW}
                : new LightStrokes.Layer[]{LightStrokes.Layer.THROUGH, LightStrokes.Layer.SHADE, LightStrokes.Layer.BODY,
                LightStrokes.Layer.GLOW};
        for (LightStrokes.Layer layer : layers) {
            LightStrokes.Pen pen = LightStrokes.open(buffers, layer, matrix, eye);
            for (Drawn each : drawn) {
                // A three-cube has no glass: nothing inside it can be seen, so its arcs crawl over its casing instead.
                boolean glassed = each.collar().radius() > 1;
                if (within) {
                    if (glassed) {
                        glassGlow(pen, each, time);
                        arcs(pen, each, time);
                        streams(pen, each, time);
                        flashes(pen, each, time);
                    }
                } else {
                    ports(pen, each, time);
                    collarRing(pen, each, time);
                    if (!glassed) {
                        edgeArcs(pen, each, time);
                    }
                    alarm(pen, each, time);
                }
            }
            LightStrokes.close(buffers, pen);
        }
    }

    /** The outermost ring's angle at this moment, in degrees - what the ports throb and the collar's ring turns by. */
    private static double ringAngle(Watch watch, double time) {
        return lerpAngle((float) (time - Math.floor(time)), watch.lastAngles[0], watch.angles[0]);
    }

    /**
     * The core of every port, lit from inside and throbbing with the shaft: the sign of work that shows on any frame,
     * glass or none. Hatch and taps; the collar has its own ring.
     */
    private static void ports(LightStrokes.Pen pen, Drawn drawn, double time) {
        if (pen.layer != LightStrokes.Layer.THROUGH) {
            return;
        }
        RiftCollarBlockEntity collar = drawn.collar();
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        boolean turning = Math.abs(collar.getSpeed()) > 0.0F;
        // Bold: this is the one sign of work a three-cube shows on every face, and it has to read at noon.
        double strength = Mth.clamp(WellheadWorks.glow(strain, turning) * 2.4D, 0.0D, 1.0D)
                * WellheadWorks.portPulse(ringAngle(drawn.watch(), time), turning, time);
        // A fed block going out in the tear flares every port white: seen from outside, whatever feeds the hatch
        // and hides the block sinking into it.
        double flare = 0.0D;
        for (long at : drawn.watch().flashes) {
            flare = Math.max(flare, 1.0D - Mth.clamp((time - at) / FLASH_TICKS, 0.0D, 1.0D));
        }
        strength = Math.max(strength, flare);
        int colour = WellheadWorks.mix(WellheadWorks.mix(WellheadWorks.glowColour(strain), TEAR_HOT, 0.45D), 0xFFFFFF, flare);
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        double out = collar.radius() + 0.5D + DECAL;
        for (Direction face : Direction.values()) {
            if (face == collar.side()) {
                continue;
            }
            Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
            Vec3 mid = middle.add(normal.scale(out));
            if (!faceSeen(pen.eye, mid, normal)) {
                continue;
            }
            Vec3 across = face.getAxis() == Direction.Axis.Y ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 along = normal.cross(across);
            // A soft halo, then the bright core over it.
            square(pen, mid, across, along, 0.42D, LightStrokes.argb(colour, 0.45D * strength), LightStrokes.argb(colour, 0.0D));
            square(pen, mid, across, along, 0.2D, LightStrokes.argb(colour, 0.9D * strength),
                    LightStrokes.argb(colour, 0.4D * strength));
        }
    }

    private static void square(LightStrokes.Pen pen, Vec3 mid, Vec3 across, Vec3 along, double half, int middle, int edge) {
        Vec3[] corners = {mid.add(across.scale(half)).add(along.scale(half)),
                mid.add(across.scale(-half)).add(along.scale(half)),
                mid.add(across.scale(-half)).add(along.scale(-half)),
                mid.add(across.scale(half)).add(along.scale(-half))};
        for (int corner = 0; corner < 4; corner++) {
            LightStrokes.quad(pen, mid, mid, corners[corner], corners[(corner + 1) % 4], middle, middle, edge, edge);
        }
    }

    /**
     * Whether a glow laid on a block's face can be seen from the eye: the face is turned to it and nothing stands
     * between. Such a glow is drawn with no depth test at all, because tested against the face it lies on it lost
     * to it - it flickered and vanished while the owner walked or sprint-jumped towards a port (2026-11-22), however
     * far off the face it stood: the view's bob and the sprint's change of field of view move the depth the face is
     * drawn at and the depth the glow is drawn at apart. One ray a face a frame, from the eye to just off the face.
     */
    private static boolean faceSeen(Vec3 eye, Vec3 onFace, Vec3 normal) {
        if (eye.subtract(onFace).dot(normal) <= 0.0D || !(Minecraft.getInstance().level instanceof ClientLevel level)) {
            return false;
        }
        Vec3 target = onFace.add(normal.scale(0.02D));
        net.minecraft.world.phys.BlockHitResult hit = level.clip(new net.minecraft.world.level.ClipContext(eye, target,
                net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE,
                net.minecraft.world.phys.shapes.CollisionContext.empty()));
        return hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /**
     * Three arcs of light round the collar's shaft hole, turned at the shaft's own speed: the shaft is seen to drive
     * the machine from outside it. Standing still with it, and dim.
     */
    private static void collarRing(LightStrokes.Pen pen, Drawn drawn, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        boolean turning = Math.abs(collar.getSpeed()) > 0.0F;
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        Direction side = collar.side();
        Vec3 normal = Vec3.atLowerCornerOf(side.getNormal());
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = up.cross(normal);
        Vec3 face = Vec3.atCenterOf(collar.getBlockPos()).add(normal.scale(0.5D + DECAL));
        // Laid on the collar's face like a port's glow, so drawn as one is: no depth test, only when seen.
        if (pen.layer != LightStrokes.Layer.THROUGH || !faceSeen(pen.eye, face, normal)) {
            return;
        }
        PlotGeometry.Frame frame = new PlotGeometry.Frame(face, normal, up, right);
        // The agitator is geared down a quarter from the shaft; the ring turns with the shaft itself.
        double turn = Math.toRadians(ringAngle(drawn.watch(), time) * 4.0D);
        double strength = turning ? 1.0D : 0.35D;
        int colour = WellheadWorks.mix(WellheadWorks.glowColour(strain), TEAR_HOT, 0.3D);
        double radius = 0.3D;
        for (int arc = 0; arc < 3; arc++) {
            double from = turn + arc * Math.PI * 2.0D / 3.0D;
            double to = from + Math.toRadians(70.0D);
            LightStrokes.arc(pen, frame, radius, from, to, 10.0D, LightStrokes.argb(colour, 0.3D * strength));
            LightStrokes.arc(pen, frame, radius, from, to, 4.0D, LightStrokes.argb(colour, 0.95D * strength));
        }
    }

    /**
     * A three-cube's arcs: with no glass to see into, they crawl along its casing edges instead, from the same
     * points the arcs of a larger frame strike inside it, pushed out to the frame's outer edges.
     */
    private static void edgeArcs(LightStrokes.Pen pen, Drawn drawn, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        if (drawn.watch().arcs.isEmpty()) {
            return;
        }
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        double weight = WellheadWorks.arcWeight(strain);
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        double chamber = WellheadWorks.chamber(collar.radius());
        double edge = collar.radius() + 0.5D + 0.03D;
        for (Arc arc : drawn.watch().arcs) {
            double age = time - arc.born();
            double fade = Mth.clamp(1.0D - age / ARC_TICKS, 0.0D, 1.0D);
            if (fade <= 0.0D) {
                continue;
            }
            double[] at = {arc.x(), arc.y(), arc.z()};
            int along = 0;
            for (int axis = 0; axis < 3; axis++) {
                if (Math.abs(Math.abs(at[axis]) - chamber) > 1.0e-6) {
                    along = axis;
                }
                at[axis] = Math.abs(Math.abs(at[axis]) - chamber) <= 1.0e-6 ? Math.signum(at[axis]) * edge
                        : at[axis] / chamber * edge;
            }
            double[] end = at.clone();
            end[along] = Mth.clamp(at[along] + (arc.seed() % 2 == 0 ? 0.9D : -0.9D), -edge, edge);
            Vec3 from = middle.add(at[0], at[1], at[2]);
            Vec3 to = middle.add(end[0], end[1], end[2]);
            int seed = arc.seed() + (int) (age / 2.0D);
            switch (pen.layer) {
                case SHADE -> LightStrokes.bolt(pen, from, to, seed, 0.12D, 7.0D * weight, LightStrokes.argb(DARK, 0.55D * fade));
                case BODY -> LightStrokes.bolt(pen, from, to, seed, 0.12D, 3.2D * weight, LightStrokes.argb(TEAR_HOT, 0.95D * fade));
                case GLOW -> LightStrokes.bolt(pen, from, to, seed, 0.12D, 11.0D * weight,
                        LightStrokes.argb(WellheadWorks.glowColour(strain), 0.5D * fade));
                default -> {
                }
            }
        }
    }

    /** The inside of the glass, lit by the tear: brightest at each face's middle, hotter as it strains. */
    private static void glassGlow(LightStrokes.Pen pen, Drawn drawn, double time) {
        if (pen.layer == LightStrokes.Layer.SHADE) {
            return;
        }
        RiftCollarBlockEntity collar = drawn.collar();
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        boolean turning = Math.abs(collar.getSpeed()) > 0.0F;
        double glow = WellheadWorks.glow(strain, turning);
        // Idle, it breathes with the tear; tearing, it throbs.
        double breath = turning ? 1.0D : 0.75D + 0.25D * Math.sin(time * Math.PI * 2.0D / WellheadWorks.BREATH_TICKS);
        double throb = 1.0D + 0.35D * Mth.clamp((strain - WellheadReactor.STRAINING) / 0.3D, 0.0D, 1.0D)
                * Math.sin(time * 0.45D);
        double strength = Mth.clamp(glow * breath * throb, 0.0D, 1.0D);
        int colour = WellheadWorks.glowColour(strain);
        // Hotter is more opaque, so amber and red still read through the glass's own violet.
        double heat = Mth.clamp((strain - WellheadReactor.STRAINING) / (WellheadReactor.CRITICAL - WellheadReactor.STRAINING),
                0.0D, 1.0D);
        double alpha = pen.layer == LightStrokes.Layer.BODY ? (0.4D + 0.3D * heat) * strength : 0.55D * strength;
        int lit = LightStrokes.argb(colour, alpha);
        int none = LightStrokes.argb(colour, 0.0D);
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        double c = WellheadWorks.chamber(collar.radius()) - 0.02D;
        for (Direction face : Direction.values()) {
            Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
            Vec3 across = face.getAxis() == Direction.Axis.Y ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 along = normal.cross(across);
            Vec3 mid = middle.add(normal.scale(c));
            Vec3[] corners = {mid.add(across.scale(c)).add(along.scale(c)), mid.add(across.scale(-c)).add(along.scale(c)),
                    mid.add(across.scale(-c)).add(along.scale(-c)), mid.add(across.scale(c)).add(along.scale(-c))};
            for (int corner = 0; corner < 4; corner++) {
                Vec3 a = corners[corner];
                Vec3 b = corners[(corner + 1) % 4];
                LightStrokes.quad(pen, mid, mid, a, b, lit, lit, none, none);
            }
        }
    }

    /** Arcs from the tear's rim to the frame: a dark core under a white-hot stroke, with a violet glow round it. */
    private static void arcs(LightStrokes.Pen pen, Drawn drawn, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        if (drawn.watch().arcs.isEmpty()) {
            return;
        }
        double strain = Mth.clamp(collar.strain(), 0.0D, 1.0D);
        double weight = WellheadWorks.arcWeight(strain);
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        for (Arc arc : drawn.watch().arcs) {
            double age = time - arc.born();
            double fade = Mth.clamp(1.0D - age / ARC_TICKS, 0.0D, 1.0D);
            if (fade <= 0.0D) {
                continue;
            }
            Vec3 to = middle.add(arc.x(), arc.y(), arc.z());
            Vec3 out = to.subtract(middle).normalize();
            // From the tear's rim, as the server gapes it, so the arc is seen leaving the tear rather than behind it.
            double rim = WellheadWorks.FULL_TEAR * (0.4D + 0.6D * strain) * WellheadWorks.tearSize(collar.radius());
            Vec3 from = middle.add(out.scale(Math.min(0.9D * rim, to.distanceTo(middle) * 0.6D)));
            double length = to.distanceTo(from);
            // A new shape every other tick, so it crackles rather than hangs.
            int seed = arc.seed() + (int) (age / 2.0D);
            double jag = length * 0.14D;
            switch (pen.layer) {
                case SHADE -> LightStrokes.bolt(pen, from, to, seed, jag, 7.0D * weight, LightStrokes.argb(DARK, 0.55D * fade));
                case BODY -> LightStrokes.bolt(pen, from, to, seed, jag, 3.2D * weight, LightStrokes.argb(TEAR_HOT, 0.95D * fade));
                case GLOW -> LightStrokes.bolt(pen, from, to, seed, jag, 11.0D * weight,
                        LightStrokes.argb(WellheadWorks.glowColour(strain), 0.5D * fade));
                default -> {
                }
            }
        }
    }

    /** Essence running from the tear out to each tap with a pipe on it, while one is drawing. */
    private static void streams(LightStrokes.Pen pen, Drawn drawn, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        if (!collar.drawing() || drawn.watch().taps.isEmpty()) {
            return;
        }
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        double c = WellheadWorks.chamber(collar.radius());
        for (Direction tap : drawn.watch().taps) {
            Vec3 normal = Vec3.atLowerCornerOf(tap.getNormal());
            Vec3 from = middle.add(normal.scale(0.3D));
            Vec3 to = middle.add(normal.scale(c));
            double length = to.distanceTo(from);
            int motes = Math.max(3, (int) Math.round(length / 0.3D));
            for (int mote = 0; mote < motes; mote++) {
                double t = time * 0.06D + mote / (double) motes;
                t -= Math.floor(t);
                double back = Math.max(0.0D, t - 0.12D / Math.max(0.2D, length));
                double fade = Math.sin(Math.PI * t);
                Vec3 head = from.add(to.subtract(from).scale(t));
                Vec3 tail = from.add(to.subtract(from).scale(back));
                switch (pen.layer) {
                    case SHADE -> LightStrokes.stroke(pen, tail, head, 7.0D, LightStrokes.argb(DARK, 0.45D * fade));
                    case BODY -> LightStrokes.stroke(pen, tail, head, 4.0D, LightStrokes.argb(ESSENCE_GLOW, 0.95D * fade));
                    case GLOW -> LightStrokes.stroke(pen, tail, head, 10.0D, LightStrokes.argb(ESSENCE_GLOW, 0.4D * fade));
                    default -> {
                    }
                }
            }
        }
    }

    /** A fed block going out in the tear: a white-hot burst that swells and fades. */
    private static void flashes(LightStrokes.Pen pen, Drawn drawn, double time) {
        if (pen.layer == LightStrokes.Layer.SHADE || drawn.watch().flashes.isEmpty()) {
            return;
        }
        // Just in front of the tear's face, which turns to the viewer and would otherwise share its plane.
        Vec3 centre = Vec3.atCenterOf(drawn.collar().centre());
        Vec3 middle = centre.add(pen.eye.subtract(centre).normalize().scale(0.12D));
        double size = Math.min(1.0D, WellheadWorks.chamber(drawn.collar().radius()));
        for (long at : drawn.watch().flashes) {
            double age = Mth.clamp((time - at) / FLASH_TICKS, 0.0D, 1.0D);
            double fade = 1.0D - age;
            double outer = size * (0.4D + 0.6D * age);
            if (pen.layer == LightStrokes.Layer.BODY) {
                LightStrokes.disc(pen, middle, 0.0D, outer * 0.6D, LightStrokes.argb(TEAR_HOT, 0.85D * fade),
                        LightStrokes.argb(TEAR_HOT, 0.0D));
            } else {
                LightStrokes.disc(pen, middle, 0.0D, outer, LightStrokes.argb(ESSENCE_GLOW, 0.7D * fade),
                        LightStrokes.argb(ESSENCE_GLOW, 0.0D));
            }
        }
    }

    /**
     * At critical, red runs round the frame's twelve edges: every edge flares on each of the server's alarm notes,
     * and a bright runner laps the top and the bottom once a second. A dark edging stands it off a noon sky.
     */
    private static void alarm(LightStrokes.Pen pen, Drawn drawn, double time) {
        RiftCollarBlockEntity collar = drawn.collar();
        double alarm = WellheadWorks.alarm(Mth.clamp(collar.strain(), 0.0D, 1.0D));
        if (alarm <= 0.0D) {
            return;
        }
        double lap = WellheadWorks.alarmLap(time);
        double beat = Math.exp(-lap * 5.0D);
        Vec3 middle = Vec3.atCenterOf(collar.centre());
        double h = collar.radius() + 0.53D;
        Vec3[] bottom = {middle.add(-h, -h, -h), middle.add(h, -h, -h), middle.add(h, -h, h), middle.add(-h, -h, h)};
        Vec3[] top = {middle.add(-h, h, -h), middle.add(h, h, -h), middle.add(h, h, h), middle.add(-h, h, h)};
        int red = WellheadWorks.CRITICAL_GLOW;
        for (int corner = 0; corner < 4; corner++) {
            int next = (corner + 1) % 4;
            edge(pen, bottom[corner], bottom[next], red, alarm, beat);
            edge(pen, top[corner], top[next], red, alarm, beat);
            edge(pen, bottom[corner], top[corner], red, alarm, beat);
        }
        if (pen.layer == LightStrokes.Layer.SHADE) {
            return;
        }
        runner(pen, top, lap, alarm);
        runner(pen, bottom, 1.0D - lap, alarm);
    }

    private static void edge(LightStrokes.Pen pen, Vec3 a, Vec3 b, int colour, double alarm, double beat) {
        switch (pen.layer) {
            case SHADE -> LightStrokes.stroke(pen, a, b, 12.0D, LightStrokes.argb(DARK, 0.6D * alarm));
            case BODY -> LightStrokes.stroke(pen, a, b, 6.5D, LightStrokes.argb(colour, alarm * (0.7D + 0.3D * beat)));
            case GLOW -> LightStrokes.stroke(pen, a, b, 18.0D, LightStrokes.argb(colour, alarm * (0.35D + 0.55D * beat)));
            default -> {
            }
        }
    }

    /** A bright stroke a quarter of a side long, lapping a square of four corners once a second. */
    private static void runner(LightStrokes.Pen pen, Vec3[] square, double lap, double alarm) {
        double along = lap * 4.0D;
        int side = Math.min(3, (int) along);
        double t = along - side;
        Vec3 a = square[side];
        Vec3 b = square[(side + 1) % 4];
        Vec3 head = a.add(b.subtract(a).scale(t));
        Vec3 tail = a.add(b.subtract(a).scale(Math.max(0.0D, t - 0.25D)));
        if (pen.layer == LightStrokes.Layer.BODY) {
            LightStrokes.stroke(pen, tail, head, 7.0D, LightStrokes.argb(0xFFE0E0, alarm));
        } else {
            LightStrokes.stroke(pen, tail, head, 20.0D, LightStrokes.argb(WellheadWorks.CRITICAL_GLOW, 0.8D * alarm));
        }
    }
}
