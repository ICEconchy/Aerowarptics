package uk.co.iceconchy.aerowarptics.mixin.rail;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.simibubi.create.content.trains.entity.TrainStatus;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import uk.co.iceconchy.aerowarptics.rail.RailGates;

/**
 * Lets a schedule's "travel to station" step reach a station through Rift Gates.
 *
 * <p>{@code DestinationInstruction.start} looks for the station only on its train's own graph. Finding none, it says
 * "No station on graph matches" and waits a little before trying again. This wraps that one message: if links
 * between gates would put such a station on the train's graph, they are asked for and the message is not given -
 * Create's own retry then finds the station and paths to it. Otherwise the message is given as before. See
 * {@code RailRouting}.
 *
 * <p>Its station on the graph but no path to it, Create says so and retries the same way; that is wrapped too, because a
 * link can come out facing the wrong way for a one-way station, and another link may not.
 *
 * <p>Nothing else lives here, and nothing may: classes in a mixin package cannot be loaded as ordinary classes.
 */
@Mixin(DestinationInstruction.class)
public abstract class DestinationInstructionMixin {

    @WrapOperation(method = "start", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/TrainStatus;failedNavigationNoTarget("
                    + "Ljava/lang/String;)V"))
    private void aerowarptics$throughTheGates(TrainStatus status, String filter, Operation<Void> original,
                                              @Local(argsOnly = true) ScheduleRuntime runtime) {
        if (!RailGates.routeThroughGates(runtime.train,
                ((DestinationInstruction) (Object) this).getFilterForRegex())) {
            original.call(status, filter);
        }
    }

    /**
     * The station is on the graph but no path reaches it: when links were just made for this train, they came out the
     * wrong way for it, so the route is planned again without them. Otherwise Create's message as before.
     */
    @WrapOperation(method = "start", at = @At(value = "INVOKE",
            target = "Lcom/simibubi/create/content/trains/entity/TrainStatus;failedNavigation()V"))
    private void aerowarptics$tryOtherGates(TrainStatus status, Operation<Void> original,
                                            @Local(argsOnly = true) ScheduleRuntime runtime) {
        if (!RailGates.retryThroughGates(runtime.train,
                ((DestinationInstruction) (Object) this).getFilterForRegex())) {
            original.call(status);
        }
    }
}
