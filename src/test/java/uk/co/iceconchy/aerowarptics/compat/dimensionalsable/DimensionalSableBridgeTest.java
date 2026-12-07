package uk.co.iceconchy.aerowarptics.compat.dimensionalsable;

import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.junit.jupiter.api.Test;

import java.lang.invoke.MethodHandle;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Finding Dimensional Sable's warp without compiling against it.
 *
 * <p>The failure this guards would not throw until a warp reached its crossing: a handle looked up with
 * the wrong name or shape resolves to nothing, and every crossing is quietly refused as unsupported - or,
 * looked up too loosely, is invoked with arguments the real method does not take. That is how 1.1.0 broke
 * crossings for a while: it moved the method to another package under another name, and this mod went on
 * looking for the 1.0.x one.
 */
class DimensionalSableBridgeTest {

    /** Stands in for {@code dev.egg.dimensionalsable.SubLevelWarper} as of Dimensional Sable 1.1.0. */
    public static final class Current {
        public static int warpConnectedSubLevels(ServerSubLevel subLevel, ServerLevel level, Vector3d position) {
            return 4;
        }

        public static int warpConnectedSubLevels(ServerSubLevel subLevel, ServerLevel level, Vector3d position,
                                                 Quaterniond orientationTransform) {
            return 5;
        }
    }

    /** Stands in for {@code dev.egg.SubLevelWarper} as of Dimensional Sable 1.0.5. */
    public static final class Legacy {
        public static int WarpSubLevel(ServerSubLevel subLevel, Level dimension, Vector3d position) {
            return 3;
        }

        /** Private, as the internal overload is. */
        private static int WarpSubLevel(ServerSubLevel subLevel, Level dimension, Vector3d position, boolean connected) {
            return 1;
        }
    }

    /** The current name with another shape, as a later version might have. */
    public static final class Changed {
        public static int warpConnectedSubLevels(ServerSubLevel subLevel, Level dimension, Vector3d position,
                                                 boolean connected) {
            return 1;
        }
    }

    /** Public in name only: the class is the stand-in for one nobody outside may call. */
    public static final class Hidden {
        private static int warpConnectedSubLevels(ServerSubLevel subLevel, ServerLevel level, Vector3d position) {
            return 1;
        }

        private static int WarpSubLevel(ServerSubLevel subLevel, Level dimension, Vector3d position) {
            return 1;
        }
    }

    private static final ClassLoader LOADER = DimensionalSableBridgeTest.class.getClassLoader();

    private static int call(MethodHandle warp) throws Throwable {
        return (int) warp.invokeExact((ServerSubLevel) null, (ServerLevel) null, new Vector3d());
    }

    @Test
    void theCurrentSignatureIsFoundAndCallable() throws Throwable {
        MethodHandle warp = DimensionalSableBridge.resolve(DimensionalSableBridge.CURRENT.on(Current.class.getName()),
                LOADER);
        assertNotNull(warp);
        assertEquals(4, call(warp), "the overload with an orientation was picked, or another method");
    }

    /** 1.0.x takes any {@code Level}; it is called through the same shape as 1.1.0, with a server level. */
    @Test
    void theLegacySignatureIsFoundAndCallableThroughTheSameShape() throws Throwable {
        MethodHandle warp = DimensionalSableBridge.resolve(DimensionalSableBridge.LEGACY.on(Legacy.class.getName()),
                LOADER);
        assertNotNull(warp);
        assertEquals(3, call(warp));
    }

    /** With both installed - which cannot happen, but a jar could carry both classes - the newer one wins. */
    @Test
    void theNewerVersionIsPreferred() throws Throwable {
        List<DimensionalSableBridge.Api> both = List.of(
                DimensionalSableBridge.CURRENT.on(Current.class.getName()),
                DimensionalSableBridge.LEGACY.on(Legacy.class.getName()));
        DimensionalSableBridge.Found found = DimensionalSableBridge.find(both, LOADER);
        assertNotNull(found);
        assertEquals("1.1.0+", found.api().version());
        assertEquals(4, call(found.warp()));
    }

    /** With only 1.0.x there, the lookup for 1.1.0 fails and falls through to it. */
    @Test
    void anOlderVersionIsStillFound() throws Throwable {
        List<DimensionalSableBridge.Api> legacyOnly = List.of(
                DimensionalSableBridge.CURRENT.on("dev.egg.dimensionalsable.NoSuchWarper"),
                DimensionalSableBridge.LEGACY.on(Legacy.class.getName()));
        DimensionalSableBridge.Found found = DimensionalSableBridge.find(legacyOnly, LOADER);
        assertNotNull(found);
        assertEquals(Legacy.class.getName(), found.api().className());
        assertEquals(3, call(found.warp()));
    }

    @Test
    void aChangedOrHiddenMethodIsUnavailableRatherThanAFailureLater() {
        assertNull(DimensionalSableBridge.resolve(DimensionalSableBridge.CURRENT.on(Changed.class.getName()), LOADER));
        assertNull(DimensionalSableBridge.resolve(DimensionalSableBridge.CURRENT.on(Hidden.class.getName()), LOADER));
        assertNull(DimensionalSableBridge.resolve(DimensionalSableBridge.LEGACY.on(Hidden.class.getName()), LOADER));
        // Each version's name on the other's class: a near miss is still a miss.
        assertNull(DimensionalSableBridge.resolve(DimensionalSableBridge.CURRENT.on(Legacy.class.getName()), LOADER));
        assertNull(DimensionalSableBridge.resolve(DimensionalSableBridge.LEGACY.on(Current.class.getName()), LOADER));
    }

    @Test
    void aMissingModIsUnavailable() {
        assertNull(DimensionalSableBridge.find(List.of(
                DimensionalSableBridge.CURRENT.on("dev.egg.dimensionalsable.NoSuchWarper"),
                DimensionalSableBridge.LEGACY.on("dev.egg.NoSuchWarper")), LOADER));
    }

    /**
     * The real thing, when its jar is in {@code Depends/} (which puts it on this classpath). Skipped
     * otherwise, because the mod is optional and nobody should need it to build - but whoever updates
     * the jar gets told straight away if the method this mod calls has gone.
     */
    @Test
    void theRealModStillHasTheMethodWhenItsJarIsPresent() {
        boolean present = false;
        for (DimensionalSableBridge.Api api : DimensionalSableBridge.KNOWN) {
            try {
                Class.forName(api.className(), false, LOADER);
                present = true;
            } catch (ClassNotFoundException e) {
                // try the next
            }
        }
        assumeTrue(present, "Dimensional Sable is not in Depends/");
        assertNotNull(DimensionalSableBridge.find(DimensionalSableBridge.KNOWN, LOADER),
                "Dimensional Sable is on the classpath but has none of the warp methods this mod knows");
    }
}
