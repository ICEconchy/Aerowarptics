package uk.co.iceconchy.aerowarptics.compat.dimensionalsable;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import uk.co.iceconchy.aerowarptics.AeroWarptics;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;

/**
 * The one place this mod touches Dimensional Sable.
 *
 * <p><a href="https://modrinth.com/mod/dimensional-sable">Dimensional Sable</a> (MIT, by HollowEgg) moves a
 * Sable sub-level, and everything joined to it, into another dimension - which Sable itself cannot do. It
 * is an optional dependency: without it, warps stay in their own dimension.
 *
 * <p>Reached by a method handle rather than compiled against, for two reasons. The mod is not on a Maven
 * repository and this project builds only against the jars in {@code Depends/}, so a compile-time
 * dependency would make every contributor fetch a jar for a feature that is off by default. And its whole
 * API is one static method, so a handle costs nothing in clarity - while a signature that changes in some
 * later version turns into "not available" here, with a line in the log, rather than a
 * {@code NoSuchMethodError} halfway through a warp.
 *
 * <p>That method has had two names, and both are looked for, newest first:
 * <ul>
 *   <li>1.1.0 on: {@code dev.egg.dimensionalsable.SubLevelWarper.warpConnectedSubLevels(ServerSubLevel,
 *       ServerLevel, Vector3d)}. This version moves each sub-level in place - same UUID, same plot - rather
 *       than rebuilding it.</li>
 *   <li>1.0.x: {@code dev.egg.SubLevelWarper.WarpSubLevel(ServerSubLevel, Level, Vector3d)}, which rebuilt
 *       every part with a new UUID at a new plot position.</li>
 * </ul>
 * Everything after the crossing works from the drive's own move and the ship's UUID before and after, so it
 * is the same code for both: under 1.1.0 the move is nothing and the UUID is the one it had.
 *
 * <p>Its README says the Simulated team is building an official API for this, and that Dimensional Sable
 * will be retired when it lands. This class is what gets replaced then.
 */
public final class DimensionalSableBridge {

    public static final String MOD_ID = "dimensional_sable";

    /** The shape every version is called through. */
    static final MethodType CALL =
            MethodType.methodType(int.class, ServerSubLevel.class, ServerLevel.class, Vector3d.class);

    /** One version's warp method: where it is, and exactly what it takes. */
    record Api(String version, String className, String method, MethodType signature) {
        /** The same method looked for on another class, for the tests' stand-ins. */
        Api on(String otherClass) {
            return new Api(version, otherClass, method, signature);
        }

        String describe() {
            return className + "." + method + signature;
        }
    }

    static final Api CURRENT = new Api("1.1.0+", "dev.egg.dimensionalsable.SubLevelWarper",
            "warpConnectedSubLevels", CALL);
    static final Api LEGACY = new Api("1.0.x", "dev.egg.SubLevelWarper", "WarpSubLevel",
            MethodType.methodType(int.class, ServerSubLevel.class, Level.class, Vector3d.class));
    /** Newest first. */
    static final List<Api> KNOWN = List.of(CURRENT, LEGACY);

    /** Resolved on first use; {@code null} inside means "looked, and it is not there". */
    @Nullable
    private static Resolved resolved;

    private record Resolved(@Nullable MethodHandle warp) {
    }

    /** A warp method found, and which version it came from. */
    record Found(Api api, MethodHandle warp) {
    }

    private DimensionalSableBridge() {
    }

    /** Whether Dimensional Sable is installed and has a method this mod knows how to call. */
    public static boolean available() {
        return handle() != null;
    }

    /**
     * Moves {@code subLevel} and every sub-level joined to it into {@code destination}, with its pose
     * position at {@code position} and its orientation unchanged.
     *
     * <p>Dimensional Sable builds each part in the destination, moves the entities it finds aboard, and
     * removes the originals last. It reports nothing but a count - none when it declined to move anything -
     * and failure is whatever it throws.
     *
     * @return how many sub-levels it moved
     * @throws IllegalStateException when Dimensional Sable is not available
     */
    public static int warp(ServerSubLevel subLevel, ServerLevel destination, Vector3d position) throws Throwable {
        MethodHandle warp = handle();
        if (warp == null) {
            throw new IllegalStateException("Dimensional Sable is not available");
        }
        return (int) warp.invokeExact(subLevel, destination, position);
    }

    @Nullable
    private static MethodHandle handle() {
        Resolved current = resolved;
        if (current == null) {
            MethodHandle warp = null;
            if (ModList.get() != null && ModList.get().isLoaded(MOD_ID)) {
                Found found = find(KNOWN, DimensionalSableBridge.class.getClassLoader());
                if (found == null) {
                    AeroWarptics.LOGGER.warn("Dimensional Sable {} is installed but has none of {} - this version "
                                    + "is not one AeroWarptics knows how to call, so warps will stay in their own "
                                    + "dimension.", installedVersion(),
                            KNOWN.stream().map(Api::describe).toList());
                } else {
                    AeroWarptics.LOGGER.info("Dimensional Sable {} found: warps can cross dimensions, through {}",
                            installedVersion(), found.api().describe());
                    warp = found.warp();
                }
            }
            current = new Resolved(warp);
            resolved = current;
        }
        return current.warp();
    }

    private static String installedVersion() {
        return ModList.get().getModContainerById(MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("(unknown version)");
    }

    /** The first of {@code apis} that resolves, or {@code null} when none does. */
    @Nullable
    static Found find(List<Api> apis, ClassLoader loader) {
        for (Api api : apis) {
            MethodHandle warp = resolve(api, loader);
            if (warp != null) {
                return new Found(api, warp);
            }
        }
        return null;
    }

    /**
     * {@code api}'s warp method, adapted to {@link #CALL}, or {@code null} when its class is missing or does
     * not have it with exactly the expected signature. Split out, and given the class name, so the lookup
     * is tested against stand-ins without the real mod.
     */
    @Nullable
    static MethodHandle resolve(Api api, ClassLoader loader) {
        try {
            // Not initialised here: that happens on the first warp, not when somebody opens a chart.
            Class<?> warper = Class.forName(api.className(), false, loader);
            return MethodHandles.publicLookup().findStatic(warper, api.method(), api.signature()).asType(CALL);
        } catch (ReflectiveOperationException | LinkageError | IllegalArgumentException e) {
            return null;
        }
    }
}
