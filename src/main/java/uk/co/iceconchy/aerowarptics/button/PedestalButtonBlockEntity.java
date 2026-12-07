package uk.co.iceconchy.aerowarptics.button;

import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import uk.co.iceconchy.aerowarptics.registry.AWBlockEntities;

import java.util.List;

/**
 * The Pedestal Button's link: a Create Redstone Link transmitter that sends whatever the button is putting out.
 *
 * <p>Built with the rest of the behaviours, not in {@code addBehavioursDeferred} as Create's own link block builds
 * its. Create only calls that on the block entity's first read of saved data - it defers there because its link
 * reads from that data whether it is a transmitter or a receiver - and a button placed fresh has none to read, so
 * a deferred link was never built: no slots, no frequency saved, nothing sent (seen in game, 2026-11-05). This
 * one is always a transmitter. It keeps no signal of its own: the button's
 * {@link PedestalButtonBlock#POWERED} is the signal, read at the moment the network asks.
 */
public class PedestalButtonBlockEntity extends SmartBlockEntity {

    private LinkBehaviour link;

    public PedestalButtonBlockEntity(BlockPos pos, BlockState state) {
        super(AWBlockEntities.PEDESTAL_BUTTON.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        link = LinkBehaviour.transmitter(this, ValueBoxTransform.Dual.makeSlots(PedestalFrequencySlot::new),
                this::signal);
        behaviours.add(link);
    }

    private int signal() {
        BlockState state = getBlockState();
        return state.hasProperty(PedestalButtonBlock.POWERED) && state.getValue(PedestalButtonBlock.POWERED) ? 15 : 0;
    }

    /** Called by the block whenever it is pressed or springs back. */
    void signalChanged() {
        if (link != null) {
            link.notifySignalChange();
        }
    }
}
