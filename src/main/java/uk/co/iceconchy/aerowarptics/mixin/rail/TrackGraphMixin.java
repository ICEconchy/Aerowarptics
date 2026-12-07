package uk.co.iceconchy.aerowarptics.mixin.rail;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import uk.co.iceconchy.aerowarptics.rail.RailPoints;

/**
 * Makes {@code TrackGraph.removeNode} invalidate an edge point in the world the point stands in.
 *
 * <p>{@code removeNode} strips every edge point off the edges next to a node and calls
 * {@code TrackEdgePoint.invalidate(level)} so each block entity builds its point again. It hands every point the one
 * level it was called with, whereas a graph that crosses a Rift Gate has points in more than one dimension, and
 * {@code invalidate} looks the block entity up in the level it is given. So the points in the other dimension were
 * stripped and never told, and never came back. The level is chosen in {@link RailPoints#levelFor}.
 *
 * <p>Nothing else lives here, and nothing may: classes in a mixin package cannot be loaded as ordinary classes.
 */
@Mixin(TrackGraph.class)
public abstract class TrackGraphMixin {

    @WrapOperation(method = "removeNode", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/signal/TrackEdgePoint;invalidate("
                    + "Lnet/minecraft/world/level/LevelAccessor;)V"))
    private void aerowarptics$invalidateInItsOwnWorld(TrackEdgePoint point, LevelAccessor level,
                                                      Operation<Void> original,
                                                      @Local(argsOnly = true) TrackNodeLocation removed) {
        original.call(point, RailPoints.levelFor(level, point, removed));
    }
}
