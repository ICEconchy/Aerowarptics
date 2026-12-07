package uk.co.iceconchy.aerowarptics.button;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import uk.co.iceconchy.aerowarptics.airship.Airship;
import uk.co.iceconchy.aerowarptics.beacon.RiftBeaconBinding;
import uk.co.iceconchy.aerowarptics.drive.DriveAssembly;
import uk.co.iceconchy.aerowarptics.drive.RiftDriveBlockEntity;
import uk.co.iceconchy.aerowarptics.network.AWNetwork;
import uk.co.iceconchy.aerowarptics.network.ClientboundWarpFeedbackPacket;
import uk.co.iceconchy.aerowarptics.registry.AWDataComponents;
import uk.co.iceconchy.aerowarptics.registry.AWSounds;
import uk.co.iceconchy.aerowarptics.trace.Trace;
import uk.co.iceconchy.aerowarptics.util.AWLang;
import uk.co.iceconchy.aerowarptics.warp.WarpFailure;
import uk.co.iceconchy.aerowarptics.warp.WarpValidator;

import java.util.List;

/**
 * An Emergency Button in hand: sneak and right-click a Rift Drive to bind it, then place it anywhere.
 *
 * <p>Bound the way a Rift Beacon is, and with the beacon's record ({@link RiftBeaconBinding}): the drive's plot
 * position, which no warp changes. Binding is the moment permission is asked - through
 * {@link WarpValidator#validatePlayer}, exactly as the beacon asks it - because pressing a placed one asks
 * nobody anything: it is an emergency stop, and the owner wanted anybody to be able to pull it.
 *
 * <p>The binding goes into the block when it is placed and comes back out on the item when it is broken (the
 * loot table copies the component), so a button can be moved without going back to the drive.
 */
public class EmergencyButtonItem extends BlockItem {

    public EmergencyButtonItem(Block block, Properties properties) {
        super(block, properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive()) {
            return super.useOn(context);
        }
        // A formed Drive Extender is its drive here too, so any face of a frame binds.
        RiftDriveBlockEntity drive = DriveAssembly.driveAt(level, context.getClickedPos());
        if (drive == null) {
            return super.useOn(context);
        }
        if (level.isClientSide || !(player instanceof ServerPlayer binder)) {
            return InteractionResult.SUCCESS;
        }
        bind(binder, context.getItemInHand(), drive);
        return InteractionResult.CONSUME;
    }

    private static void bind(ServerPlayer player, ItemStack held, RiftDriveBlockEntity drive) {
        WarpFailure permission = WarpValidator.validatePlayer(player, drive);
        Trace.log(Trace.BEACON, "{} binding an emergency button to drive {} -> {}", Trace.who(player),
                Trace.pos(drive.getBlockPos()), permission.isFailure() ? permission.getSerializedName() : "bound");
        if (permission.isFailure()) {
            AWNetwork.sendTo(player, new ClientboundWarpFeedbackPacket(permission));
            return;
        }
        Airship airship = drive.airship();
        String ship = airship == null || airship.name() == null ? "" : airship.name();
        held.set(AWDataComponents.EMERGENCY_BINDING.get(),
                new RiftBeaconBinding(player.level().dimension(), drive.getBlockPos(), ship));
        AWLang.translate("emergency_button.bound", shipName(ship)).sendStatus(player);
        player.level().playSound(null, player.blockPosition(), AWSounds.DESTINATION_LOCK.get(),
                SoundSource.PLAYERS, 0.7F, 0.8F);
    }

    /** What to call a bound ship: its name, or the console's word for one without. */
    static String shipName(String ship) {
        return ship == null || ship.isEmpty() ? AWLang.translate("gui.rift_navigation.unnamed_ship").string() : ship;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        RiftBeaconBinding binding = stack.get(AWDataComponents.EMERGENCY_BINDING.get());
        if (binding == null) {
            tooltip.add(AWLang.translate("emergency_button.tip.unbound").component()
                    .copy().withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.add(AWLang.translate("emergency_button.tip.bound", shipName(binding.shipLabel())).component()
                .copy().withStyle(ChatFormatting.RED));
        tooltip.add(AWLang.translate("emergency_button.tip.rebind").component()
                .copy().withStyle(ChatFormatting.DARK_GRAY));
    }
}
