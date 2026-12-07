package uk.co.iceconchy.aerowarptics.button;

import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.jetbrains.annotations.Nullable;
import uk.co.iceconchy.aerowarptics.AWConfig;
import uk.co.iceconchy.aerowarptics.beacon.RiftBeaconBinding;
import uk.co.iceconchy.aerowarptics.drive.EmergencyStop;
import uk.co.iceconchy.aerowarptics.drive.RiftDriveBlockEntity;
import uk.co.iceconchy.aerowarptics.registry.AWBlockEntities;
import uk.co.iceconchy.aerowarptics.registry.AWDataComponents;
import uk.co.iceconchy.aerowarptics.registry.AWSounds;
import uk.co.iceconchy.aerowarptics.trace.Trace;
import uk.co.iceconchy.aerowarptics.util.AWLang;

import java.util.List;

/**
 * An Emergency Button: the drive it is bound to, and its glass cover.
 *
 * <p>Two clicks, by the owner's wish, on two different things: the cover is lifted or let drop by clicking the
 * cover, and the button is pressed by clicking the button, which the cover hides until it is up (see
 * {@link CoverGeometry}). The cover also drops shut by itself {@code emergencyLidTicks} after it was last touched,
 * so a button left alone goes back to being hard to press by accident. When it moved is kept here, for the
 * renderer to swing it; whether it is up is mirrored into the block state's {@link EmergencyButtonBlock#OPEN},
 * which is what the hit box follows.
 *
 * <p>Pressing asks the drive and nobody else ({@link RiftDriveBlockEntity#emergencyStop}). The drive is found by
 * the binding's plot position in the binding's own dimension, and only if its chunk is already loaded: a ship
 * that is not loaded is not warping, and a button must never be the thing that drags one in.
 */
public class EmergencyButtonBlockEntity extends SmartBlockEntity {

    /** How long the button stays down after a press, in ticks: a stone button's. */
    public static final int PRESS_TICKS = 20;

    @Nullable
    private RiftBeaconBinding binding;
    private boolean lidOpen;
    /** Game time the cover was last lifted or let drop, or -1 for never - read by the renderer. */
    private long lidChangedAt = -1L;
    /** Game time the cover drops shut, while it is up. Server only. */
    private long lidCloseAt;
    /** Game time the button springs back up, while it is down. Server only. */
    private long releaseAt;

    public EmergencyButtonBlockEntity(BlockPos pos, BlockState state) {
        super(AWBlockEntities.EMERGENCY_BUTTON.get(), pos, state);
    }

    @Override
    public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
    }

    @Nullable
    public RiftBeaconBinding binding() {
        return binding;
    }

    public boolean lidOpen() {
        return lidOpen;
    }

    public long lidChangedAt() {
        return lidChangedAt;
    }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel)) {
            return;
        }
        long now = level.getGameTime();
        BlockState state = getBlockState();
        if (state.getValue(EmergencyButtonBlock.PRESSED) && now >= releaseAt) {
            level.setBlock(worldPosition, state.setValue(EmergencyButtonBlock.PRESSED, false), Block.UPDATE_ALL);
            level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_OFF, SoundSource.BLOCKS, 0.6F, 0.5F);
            return;
        }
        if (lidOpen && now >= lidCloseAt && !state.getValue(EmergencyButtonBlock.PRESSED)) {
            setLid(false);
            level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5F, 1.6F);
        }
    }

    /** One click by {@code player} on a part of the button: the cover lifts or drops, the button presses. */
    void use(ServerPlayer player, CoverGeometry.Part part) {
        if (level == null || part == CoverGeometry.Part.BODY) {
            return;
        }
        long now = level.getGameTime();
        BlockState state = getBlockState();
        if (part == CoverGeometry.Part.COVER) {
            // Not onto a button still down: it is let drop once the button has sprung back, by the timer.
            if (lidOpen && state.getValue(EmergencyButtonBlock.PRESSED)) {
                return;
            }
            setLid(!lidOpen);
            if (lidOpen) {
                lidCloseAt = now + AWConfig.EMERGENCY_LID_TICKS.get();
                level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.5F, 1.6F);
            } else {
                level.playSound(null, worldPosition, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5F, 1.6F);
            }
            return;
        }
        // The button can only be hit with the cover up, but a click is a packet, and the cover may have dropped
        // since it was sent.
        if (!lidOpen || state.getValue(EmergencyButtonBlock.PRESSED)) {
            return;
        }
        if (binding == null) {
            AWLang.translate("emergency_button.unbound").sendStatus(player);
            return;
        }
        releaseAt = now + PRESS_TICKS;
        // Held up until the button is back, and a moment more, so the cover never closes on a pressed button.
        lidCloseAt = Math.max(lidCloseAt, releaseAt + PRESS_TICKS);
        level.setBlock(worldPosition, state.setValue(EmergencyButtonBlock.PRESSED, true), Block.UPDATE_ALL);
        level.playSound(null, worldPosition, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.8F, 0.4F);
        level.playSound(null, worldPosition, AWSounds.WARP_FAILED.get(), SoundSource.BLOCKS, 0.5F, 1.8F);
        level.gameEvent(player, GameEvent.BLOCK_ACTIVATE, worldPosition);
        press(player);
    }

    /** Finds the bound drive and tells it to stop, then says what came of it. */
    private void press(ServerPlayer player) {
        String ship = EmergencyButtonItem.shipName(binding.shipLabel());
        ServerLevel driveLevel = player.server.getLevel(binding.dimension());
        RiftDriveBlockEntity drive = driveLevel != null && driveLevel.isLoaded(binding.drivePos())
                && driveLevel.getBlockEntity(binding.drivePos()) instanceof RiftDriveBlockEntity found
                ? found : null;
        if (drive == null) {
            Trace.log(Trace.BEACON, "{} pressed the emergency button at {}: drive {} in {} not loaded",
                    Trace.who(player), Trace.pos(worldPosition), Trace.pos(binding.drivePos()),
                    binding.dimension().location());
            AWLang.translate("emergency_button.not_loaded", ship).sendStatus(player);
            return;
        }
        EmergencyStop.Action action = drive.emergencyStop(player);
        String key = switch (action) {
            case HALT, THROW_BACK -> "emergency_button.stopped";
            case BRAKE -> "emergency_button.braking";
            case ALREADY_STOPPING -> "emergency_button.already";
            case NOTHING_TO_STOP -> "emergency_button.nothing";
        };
        AWLang.translate(key, ship).style(action.stops() ? ChatFormatting.RED : ChatFormatting.GRAY)
                .sendStatus(player);
    }

    private void setLid(boolean open) {
        lidOpen = open;
        lidChangedAt = level == null ? 0L : level.getGameTime();
        if (level != null) {
            BlockState state = getBlockState();
            if (state.hasProperty(EmergencyButtonBlock.OPEN) && state.getValue(EmergencyButtonBlock.OPEN) != open) {
                level.setBlock(worldPosition, state.setValue(EmergencyButtonBlock.OPEN, open), Block.UPDATE_ALL);
            }
        }
        setChanged();
        sendData();
    }

    // ------------------------------------------------------------ the binding, item and block

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        binding = input.get(AWDataComponents.EMERGENCY_BINDING.get());
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (binding != null) {
            components.set(AWDataComponents.EMERGENCY_BINDING.get(), binding);
        }
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Binding");
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        if (binding != null) {
            RiftBeaconBinding.CODEC.encodeStart(NbtOps.INSTANCE, binding)
                    .result().ifPresent(encoded -> tag.put("Binding", encoded));
        }
        tag.putBoolean("LidOpen", lidOpen);
        tag.putLong("LidChangedAt", lidChangedAt);
        if (!clientPacket) {
            tag.putLong("LidCloseAt", lidCloseAt);
            tag.putLong("ReleaseAt", releaseAt);
        }
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        binding = tag.contains("Binding")
                ? RiftBeaconBinding.CODEC.parse(NbtOps.INSTANCE, tag.get("Binding")).result().orElse(null)
                : null;
        lidOpen = tag.getBoolean("LidOpen");
        lidChangedAt = tag.contains("LidChangedAt") ? tag.getLong("LidChangedAt") : -1L;
        if (!clientPacket) {
            lidCloseAt = tag.getLong("LidCloseAt");
            releaseAt = tag.getLong("ReleaseAt");
        }
    }
}
