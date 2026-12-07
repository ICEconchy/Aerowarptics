package uk.co.iceconchy.aerowarptics.client.screen;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import uk.co.iceconchy.aerowarptics.astrolabe.DestinationSurvey;
import uk.co.iceconchy.aerowarptics.client.screen.AWLayout.Rect;
import uk.co.iceconchy.aerowarptics.network.ClientboundProbePacket;
import uk.co.iceconchy.aerowarptics.network.ServerboundProbePacket;
import uk.co.iceconchy.aerowarptics.probe.ProbeBearing;
import uk.co.iceconchy.aerowarptics.probe.ProbeDimensions;
import uk.co.iceconchy.aerowarptics.probe.ProbeSounding;
import uk.co.iceconchy.aerowarptics.probe.ProbeState;
import uk.co.iceconchy.aerowarptics.probe.ProbeVerdict;
import uk.co.iceconchy.aerowarptics.util.AWLang;
import uk.co.iceconchy.aerowarptics.warp.ArrivalHeight;

import java.util.ArrayList;
import java.util.List;

/**
 * The Rift Probe's panel: aim a sounding, throw it, and look at what comes back.
 *
 * <p>Four controls and one picture. The box in the corner says which dimension, the dial says which
 * way, the first slider says how far, and the map is the answer - which is the same map the Astrolabe
 * draws of an anchor, on purpose. A pilot deciding whether to commit a hull to somewhere nobody has
 * been should be reading the same kind of evidence they read everywhere else, not a score out of ten.
 * The second slider is not about the reading at all: it is how far above the ground that reading found
 * the ship should come in, and so it is the one control that can still be moved while a sounding is
 * out.
 *
 * <p>Nothing here decides anything. The bearing, the range and the sounding are all the server's; the
 * screen sends the request and draws the reply, because a sounding is a request to generate terrain
 * and that is not something a client gets to do on its own say-so.
 */
@OnlyIn(Dist.CLIENT)
public class RiftProbeScreen extends AWWindowScreen {

    private static final int REFRESH_INTERVAL = 10;

    private static final AWLayouts.Probe LAYOUT = AWLayouts.probe();

    private ClientboundProbePacket data;

    @Nullable
    private ProbeSounding reading;
    @Nullable
    private SurveyTexture texture;
    /** Whether the reading currently on screen is the one the server says the probe holds. */
    private boolean readingCurrent;

    private int refreshTimer = REFRESH_INTERVAL;
    private int ticksOpen;

    /** The needle chases the dial rather than snapping, so a change of bearing reads as a turn. */
    private final AWAnim.Eased needle = new AWAnim.Eased(0.35F);
    private final AWAnim.Eased fill = new AWAnim.Eased(0.25F);
    private final AWAnim.Eased reach = new AWAnim.Eased(0.3F);

    private Button soundButton;
    private Button courseButton;

    private boolean draggingRange;
    private boolean draggingHeight;

    /** Whether the dimension box's list is hanging open, and how far down it has been scrolled. */
    private boolean dimensionOpen;
    private int dimensionScroll;

    public RiftProbeScreen(ClientboundProbePacket data) {
        super(AWLang.translate("gui.rift_probe.title").component());
        this.data = data;
        this.needle.snap(data.bearing().degrees());
        this.fill.snap(supplyFraction(data));
        this.reach.snap(data.reachProgress());
    }

    public boolean matches(BlockPos probePos) {
        return data.probePos().equals(probePos);
    }

    public void accept(ClientboundProbePacket packet) {
        boolean sameProbe = packet.probePos().equals(data.probePos());
        this.data = packet;
        if (!sameProbe) {
            dropReading();
        }
        // A reading the server no longer has is a picture of a bearing the dial has since moved off.
        if (!packet.hasReading()) {
            dropReading();
        } else if (reading == null && !readingCurrent) {
            requestReading();
        }
        if (packet.arrivalHeight() == sentHeight) {
            sentHeight = ArrivalHeight.UNSET;
        }
        // A list left hanging open over a probe that can no longer be re-aimed would be offering rows
        // the server will ignore.
        if (!dimensionUsable()) {
            dimensionOpen = false;
        }
        aimNeedle(packet.bearing());
        fill.set(supplyFraction(packet));
        reach.set(packet.reachProgress());
        updateButtons();
    }

    public void acceptReading(ProbeSounding sounding) {
        dropReading();
        reading = sounding;
        readingCurrent = true;
        texture = SurveyTexture.of(sounding.survey());
    }

    private void dropReading() {
        reading = null;
        readingCurrent = false;
        releaseTexture();
    }

    private void releaseTexture() {
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }

    private static float supplyFraction(ClientboundProbePacket packet) {
        return packet.capacity() <= 0 ? 0.0F : packet.essence() / (float) packet.capacity();
    }

    /**
     * Turns the needle the short way round.
     *
     * <p>Without this a sounding aimed from north-west to north swings three hundred and fifteen
     * degrees the wrong way, which reads as the instrument being broken rather than being adjusted.
     */
    private void aimNeedle(ProbeBearing bearing) {
        float target = bearing.degrees();
        float current = needle.target();
        float delta = ((target - current) % 360.0F + 540.0F) % 360.0F - 180.0F;
        needle.set(current + delta);
    }

    @Override
    protected void init() {
        setWindowSize(AWLayouts.PROBE_WIDTH, AWLayouts.PROBE_HEIGHT);
        super.init();
        placeWindow(AWLayouts.PROBE_WIDTH, AWLayouts.PROBE_HEIGHT);
        clearWidgets();

        soundButton = AWButton.builder(AWLang.translate("gui.rift_probe.sound").component(), b -> {
            PacketDistributor.sendToServer(ServerboundProbePacket.sound(data.probePos()));
            playClick(1.0F);
        }).bounds(guiLeft + LAYOUT.sound().x(), guiTop + LAYOUT.sound().y(),
                LAYOUT.sound().width(), LAYOUT.sound().height()).build();

        courseButton = AWButton.builder(AWLang.translate("gui.rift_probe.set_course").component(), b -> {
            PacketDistributor.sendToServer(ServerboundProbePacket.setCourse(data.probePos()));
            playClick(1.2F);
        }).bounds(guiLeft + LAYOUT.course().x(), guiTop + LAYOUT.course().y(),
                LAYOUT.course().width(), LAYOUT.course().height()).build();

        addRenderableWidget(soundButton);
        addRenderableWidget(courseButton);
        updateButtons();

        if (data.hasReading() && reading == null) {
            requestReading();
        }
    }

    @Override
    public void removed() {
        releaseTexture();
        super.removed();
    }

    private void updateButtons() {
        if (soundButton == null || courseButton == null) {
            return;
        }
        boolean busy = data.state().busy();
        soundButton.active = !busy && data.affordable();
        soundButton.setMessage(busy
                ? AWLang.translate("gui.rift_probe.sounding").component()
                : AWLang.translate("gui.rift_probe.sound").component());
        courseButton.active = data.hasReading() && data.verdict().usable()
                && data.hasDrive() && !data.isCourse();
        courseButton.setMessage(data.isCourse()
                ? AWLang.translate("gui.rift_probe.course_set").component()
                : AWLang.translate("gui.rift_probe.set_course").component());
    }

    private void requestReading() {
        PacketDistributor.sendToServer(ServerboundProbePacket.fetchReading(data.probePos()));
    }

    private void playClick(float pitch) {
        if (minecraft != null && minecraft.player != null) {
            minecraft.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.25F, pitch);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        // Into window coordinates, so the dial and slider are hit where they are drawn when the window
        // is scaled down to fit. An identity when it fits, which is the common case.
        mouseX = unscaleX(mouseX);
        mouseY = unscaleY(mouseY);
        if (dimensionOpen) {
            // An open list takes the click whatever is under it: on a row it picks that dimension, and
            // anywhere else it only closes. Otherwise a click meant to dismiss the list would also
            // turn the dial or press the button it happened to be hanging over.
            int picked = AWDropdown.optionAt(dimensionList(), mouseX - guiLeft, mouseY - guiTop,
                    dimensionScroll, data.dimensions().size());
            dimensionOpen = false;
            if (picked >= 0 && picked != data.dimensionIndex()) {
                PacketDistributor.sendToServer(
                        ServerboundProbePacket.dimension(data.probePos(), data.dimensions().get(picked)));
                playClick(1.1F);
            }
            return true;
        }
        if (LAYOUT.dimension().contains(mouseX - guiLeft, mouseY - guiTop)) {
            if (dimensionUsable()) {
                dimensionOpen = true;
                dimensionScroll = AWDropdown.scrollToShow(data.dimensionIndex(), data.dimensions().size());
                playClick(1.0F);
            }
            return true;
        }
        Rect compass = LAYOUT.compass();
        if (!data.state().busy() && compass.contains(mouseX - guiLeft, mouseY - guiTop)) {
            ProbeBearing picked = bearingAt(mouseX, mouseY);
            if (picked != null && picked != data.bearing()) {
                PacketDistributor.sendToServer(ServerboundProbePacket.bearing(data.probePos(), picked));
                aimNeedle(picked);
                playClick(1.1F);
            }
            return true;
        }
        if (!data.state().busy() && sliderTrack(LAYOUT.range()).contains(mouseX - guiLeft, mouseY - guiTop)) {
            draggingRange = true;
            dragRange(mouseX);
            return true;
        }
        // Not held back while busy, unlike the two above: the height changes nothing about a sounding.
        if (sliderTrack(LAYOUT.height()).contains(mouseX - guiLeft, mouseY - guiTop)) {
            draggingHeight = true;
            dragHeight(mouseX);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        mouseX = unscaleX(mouseX);
        mouseY = unscaleY(mouseY);
        if (draggingRange) {
            dragRange(mouseX);
            return true;
        }
        if (draggingHeight) {
            dragHeight(mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        mouseX = unscaleX(mouseX);
        mouseY = unscaleY(mouseY);
        if (draggingRange) {
            draggingRange = false;
            // Sent on release rather than on every pixel of the drag: the server clamps and echoes
            // back, and a packet per mouse-move would be a packet per frame.
            PacketDistributor.sendToServer(ServerboundProbePacket.range(data.probePos(), pendingRange));
            playClick(0.9F);
            return true;
        }
        if (draggingHeight) {
            draggingHeight = false;
            sendHeight(pendingHeight);
            playClick(0.9F);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    /**
     * A block at a time under the wheel, over the height slider.
     *
     * <p>The slider spans the server's whole ceiling in about a hundred and forty pixels, which is
     * right for "high" and hopeless for "exactly six". Each notch is its own packet, but a notch is a
     * deliberate click of a wheel rather than a frame of a drag.
     */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        double x = unscaleX(mouseX);
        double y = unscaleY(mouseY);
        if (dimensionOpen) {
            // The wheel belongs to the list while it is open - over the height slider included, which
            // it may well be hanging across on a server with enough dimensions.
            dimensionScroll = AWDropdown.clampScroll(dimensionScroll - (int) Math.signum(scrollY),
                    data.dimensions().size());
            return true;
        }
        if (scrollY != 0.0D && !draggingHeight && LAYOUT.height().contains(x - guiLeft, y - guiTop)) {
            int next = Math.max(0, Math.min(data.maximumArrivalHeight(),
                    shownHeight() + (int) Math.signum(scrollY)));
            if (next != shownHeight()) {
                sendHeight(next);
                playClick(1.0F);
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    /** Escape closes the list before it closes the panel, as it would any other open menu. */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (dimensionOpen && key == GLFW.GLFW_KEY_ESCAPE) {
            dimensionOpen = false;
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    /**
     * Whether the dimension box opens.
     *
     * <p>Not while a sounding is out, like the dial and the range - and not at all on a server that
     * offers a probe nowhere but where it stands, where the box is only a label.
     */
    private boolean dimensionUsable() {
        return data.canChangeDimension() && !data.state().busy();
    }

    private Rect dimensionList() {
        return AWDropdown.list(LAYOUT.dimension(), data.dimensions().size());
    }

    private String dimensionName(@Nullable ResourceLocation dimension) {
        return dimension == null ? "-" : ProbeDimensions.name(dimension).getString();
    }

    /** What the slider is showing while it is being dragged, before the server has agreed. */
    private int pendingRange;

    private void dragRange(double mouseX) {
        Rect track = sliderTrack(LAYOUT.range());
        double fraction = (mouseX - guiLeft - track.x()) / Math.max(1, track.width());
        fraction = Math.max(0.0D, Math.min(1.0D, fraction));
        int span = data.maximumRange() - data.minimumRange();
        // Snapped to a round number, because nobody wants a sounding at 3,847 blocks.
        int step = Math.max(1, span / 96);
        double along = fraction * span;
        int snapped = (int) Math.round(along / step) * step;
        // The top is a notch of its own: the span is seldom a whole number of steps, and without this
        // the far end of the bar stopped up to a step short of the server's maximum.
        if (span - along < Math.abs(along - snapped)) {
            snapped = span;
        }
        pendingRange = data.minimumRange() + snapped;
        pendingRange = Math.min(data.maximumRange(), Math.max(data.minimumRange(), pendingRange));
    }

    private int shownRange() {
        return draggingRange ? pendingRange : data.range();
    }

    /** The height the slider is showing while it is dragged, before the server has agreed. */
    private int pendingHeight;

    private void dragHeight(double mouseX) {
        Rect track = sliderTrack(LAYOUT.height());
        double fraction = (mouseX - guiLeft - track.x()) / Math.max(1, track.width());
        fraction = Math.max(0.0D, Math.min(1.0D, fraction));
        // Whole blocks, not round numbers: unlike a range, an exact height is the point.
        pendingHeight = (int) Math.round(fraction * Math.max(0, data.maximumArrivalHeight()));
    }

    /**
     * The last height sent, shown until the server's reply catches up with it.
     *
     * <p>Without it the slider snaps back to the old height for the round trip after a release, and a
     * wheel turned three notches before the first reply lands moves one block rather than three,
     * because every notch counted up from the same stale number. Given up on after a second, so a
     * height the server clamped to something else cannot hold the panel on a number it never agreed to.
     */
    private int sentHeight = ArrivalHeight.UNSET;
    private int sentHeightTicks;

    private void sendHeight(int blocks) {
        sentHeight = blocks;
        sentHeightTicks = 0;
        PacketDistributor.sendToServer(ServerboundProbePacket.arrivalHeight(data.probePos(), blocks));
    }

    private int shownHeight() {
        if (draggingHeight) {
            return pendingHeight;
        }
        return sentHeight >= 0 ? sentHeight : data.arrivalHeight();
    }

    /** The draggable strip along the foot of either slider panel. */
    private static Rect sliderTrack(Rect panel) {
        return new Rect(panel.x() + 4, panel.y() + panel.height() - 16, panel.width() - 8, 10);
    }

    @Nullable
    private ProbeBearing bearingAt(double mouseX, double mouseY) {
        Rect compass = LAYOUT.compass();
        double dx = mouseX - guiLeft - compass.centreX();
        double dy = mouseY - guiTop - compass.centreY();
        if (dx * dx + dy * dy < 36.0D) {
            return null; // the hub is not a direction
        }
        double degrees = Math.toDegrees(Math.atan2(dx, -dy));
        if (degrees < 0.0D) {
            degrees += 360.0D;
        }
        return ProbeBearing.byIndex((int) Math.round(degrees / 45.0D));
    }

    @Override
    public void tick() {
        super.tick();
        ticksOpen++;
        needle.tick();
        fill.tick();
        reach.tick();
        if (sentHeight >= 0 && ++sentHeightTicks > 20) {
            sentHeight = ArrivalHeight.UNSET;
        }
        if (--refreshTimer <= 0) {
            refreshTimer = REFRESH_INTERVAL;
            PacketDistributor.sendToServer(ServerboundProbePacket.open(data.probePos()));
        }
    }

    // ----------------------------------------------------------------- render

    @Override
    protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        AWScreenStyle.window(graphics, guiLeft, guiTop, AWLayouts.PROBE_WIDTH, AWLayouts.PROBE_HEIGHT);

        ProbeState state = data.state();
        int statusColour = switch (state) {
            case FAILED -> AWScreenStyle.BAD;
            case REACHING -> AWScreenStyle.ACCENT;
            case COMPLETE -> AWScreenStyle.OK;
            default -> AWScreenStyle.LABEL;
        };
        AWScreenStyle.header(graphics, font, guiLeft, guiTop, LAYOUT.header(),
                AWLang.translate("gui.rift_probe.title").component(),
                AWLang.translate(data.aboard() ? "gui.rift_probe.aboard" : "gui.rift_probe.grounded").string(),
                "",
                AWLang.translate(state.translationKey()).component(),
                statusColour,
                data.aboard() ? AWScreenStyle.LABEL : AWScreenStyle.WARN);

        renderDimension(graphics, mouseX, mouseY);
        renderCompass(graphics, partialTicks);
        renderRange(graphics);
        renderHeight(graphics);
        renderSupply(graphics, partialTicks);
        renderReading(graphics, partialTicks);
        renderVerdict(graphics);
    }

    /**
     * The dimension box, closed: the dimension being scanned, and the mark that says there are others.
     *
     * <p>Lit like a control only when it is one. On a server that keeps probes to their own dimension it
     * still says which that is, in the colour of a label, with no mark - a box that looked as though it
     * opened and did not would be a bug report.
     */
    private void renderDimension(GuiGraphics graphics, int mouseX, int mouseY) {
        Rect box = LAYOUT.dimension();
        int left = guiLeft + box.x();
        int top = guiTop + box.y();
        boolean usable = dimensionUsable();
        boolean lit = usable && (dimensionOpen || box.contains(mouseX - guiLeft, mouseY - guiTop));

        AWScreenStyle.field(graphics, left, top, box.width(), box.height(), lit);
        AWScreenStyle.frame(graphics, left, top, box.width(), box.height(),
                lit ? AWScreenStyle.ACCENT : usable ? AWScreenStyle.ACCENT_DIM : AWScreenStyle.RULE);

        int room = box.width() - 6 - (data.canChangeDimension() ? 9 : 0);
        graphics.drawString(font, AWScreenStyle.trim(font, dimensionName(data.dimension()), room),
                left + 3, top + 2, usable ? AWScreenStyle.VALUE : AWScreenStyle.LABEL, false);
        if (data.canChangeDimension()) {
            AWScreenStyle.chevron(graphics, left + box.width() - 9, top + 5, dimensionOpen,
                    usable ? AWScreenStyle.ACCENT : AWScreenStyle.LABEL);
        }
    }

    /**
     * The open list, and the box's tooltip while it is closed.
     *
     * <p>Drawn after everything else and lifted towards the viewer, because it hangs across the status
     * line and the top of the map - and, on a server with a long list, the dial. Its background is solid
     * where every other panel's is glass: a map showing through a list of names is neither.
     */
    @Override
    protected void renderWindowForeground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        super.renderWindowForeground(graphics, mouseX, mouseY, partialTicks);
        if (!dimensionOpen) {
            if (LAYOUT.dimension().contains(mouseX - guiLeft, mouseY - guiTop)) {
                List<FormattedCharSequence> lines = new ArrayList<>(font.split(
                        AWLang.translate("gui.rift_probe.dimension").component(), 170));
                if (!data.canChangeDimension()) {
                    lines.addAll(font.split(AWLang.translate("gui.rift_probe.dimension_locked").component()
                            .copy().withStyle(ChatFormatting.GRAY), 170));
                }
                graphics.renderTooltip(font, lines, mouseX, mouseY);
            }
            return;
        }

        List<ResourceLocation> options = data.dimensions();
        Rect list = dimensionList();
        int left = guiLeft + list.x();
        int top = guiTop + list.y();
        int scroll = AWDropdown.clampScroll(dimensionScroll, options.size());
        int rows = AWDropdown.visibleRows(options.size());
        int hovered = AWDropdown.optionAt(list, mouseX - guiLeft, mouseY - guiTop, scroll, options.size());

        graphics.pose().pushPose();
        graphics.pose().translate(0.0F, 0.0F, 200.0F);
        AWScreenStyle.dropdown(graphics, left, top, list.width(), list.height());
        for (int row = 0; row < rows; row++) {
            int option = row + scroll;
            int y = top + AWLayout.INSET + row * AWDropdown.ROW;
            boolean chosen = option == data.dimensionIndex();
            if (option == hovered) {
                AWScreenStyle.row(graphics, left + 1, y, left + list.width() - 1, y + AWDropdown.ROW,
                        AWAnim.fade(AWScreenStyle.ACCENT, 0.18F));
            }
            if (chosen) {
                AWScreenStyle.selectionBar(graphics, left + 1, y + 1, AWDropdown.ROW - 2, AWScreenStyle.ACCENT);
            }
            graphics.drawString(font, AWScreenStyle.trim(font, dimensionName(options.get(option)), list.width() - 12),
                    left + 5, y + 2, chosen ? AWScreenStyle.ACCENT : AWScreenStyle.VALUE, false);
        }
        AWScreenStyle.scrollbar(graphics, left + list.width() - 1, top + AWLayout.INSET, rows * AWDropdown.ROW,
                options.size(), rows, scroll);
        graphics.pose().popPose();
    }

    /**
     * The bearing dial.
     *
     * <p>Eight points around a ring, the chosen one lit, and a needle that turns to it. While a
     * sounding is out, a sweep runs round the ring - which is the only honest thing to show, because
     * what the probe is actually doing is waiting for ground to exist and there is no progress to
     * report beyond "still going".
     */
    private void renderCompass(GuiGraphics graphics, float partialTicks) {
        Rect panel = LAYOUT.compass();
        AWScreenStyle.panel(graphics, guiLeft, guiTop, panel);

        int cx = guiLeft + panel.centreX();
        int cy = guiTop + panel.centreY() + 4;
        int radius = Math.min(panel.width(), panel.height() - 12) / 2 - 12;

        graphics.drawString(font, AWLang.translate("gui.rift_probe.bearing").component(),
                guiLeft + panel.x() + 2, guiTop + panel.y() + 2, AWScreenStyle.LABEL, false);

        float sweepPhase = data.state().busy() ? AWAnim.sweep(ticksOpen + partialTicks, 40.0F) : -1.0F;

        for (ProbeBearing point : ProbeBearing.values()) {
            double radians = Math.toRadians(point.degrees());
            int tx = cx + (int) Math.round(Math.sin(radians) * radius);
            int ty = cy - (int) Math.round(Math.cos(radians) * radius);
            boolean chosen = point == data.bearing();

            int colour = chosen ? AWScreenStyle.ACCENT : AWScreenStyle.LABEL;
            if (sweepPhase >= 0.0F) {
                // The sweep brightens each point as it passes, so the ring reads as being scanned.
                float distance = Math.abs(AWAnim.sweep(ticksOpen + partialTicks, 40.0F)
                        - point.ordinal() / (float) ProbeBearing.values().length);
                float near = Math.max(0.0F, 1.0F - Math.min(distance, 1.0F - distance) * 6.0F);
                colour = AWAnim.blend(colour, AWScreenStyle.ACCENT, near);
            }

            String label = point.abbreviation();
            graphics.drawString(font, label, tx - font.width(label) / 2, ty - 4, colour, false);
        }

        // The needle, drawn as a run of shrinking dots so it stays legible at any GUI scale.
        double angle = Math.toRadians(needle.get(partialTicks));
        for (int step = 3; step <= radius - 8; step += 3) {
            int nx = cx + (int) Math.round(Math.sin(angle) * step);
            int ny = cy - (int) Math.round(Math.cos(angle) * step);
            float along = step / (float) Math.max(1, radius - 8);
            int colour = AWAnim.blend(AWScreenStyle.ACCENT_DIM, AWScreenStyle.ACCENT, along);
            graphics.fill(nx - 1, ny - 1, nx + 1, ny + 1, colour);
        }
        graphics.fill(cx - 2, cy - 2, cx + 2, cy + 2, AWScreenStyle.TITLE);
    }

    private void renderRange(GuiGraphics graphics) {
        int span = Math.max(1, data.maximumRange() - data.minimumRange());
        renderSlider(graphics, LAYOUT.range(), AWLang.translate("gui.rift_probe.range").component(),
                AWLang.distance(shownRange()), (shownRange() - data.minimumRange()) / (float) span);
    }

    private void renderHeight(GuiGraphics graphics) {
        renderSlider(graphics, LAYOUT.height(),
                AWLang.translate("gui.rift_probe.arrival_height").component(),
                AWLang.distance(shownHeight()),
                shownHeight() / (float) Math.max(1, data.maximumArrivalHeight()));
    }

    /** One slider panel: its caption and value along the top, the track and knob along the foot. */
    private void renderSlider(GuiGraphics graphics, Rect panel, Component caption, String value,
                              float fraction) {
        AWScreenStyle.panel(graphics, guiLeft, guiTop, panel);

        int left = guiLeft + panel.x() + 2;
        int top = guiTop + panel.y() + 2;
        graphics.drawString(font, caption, left, top, AWScreenStyle.LABEL, false);
        graphics.drawString(font, value, guiLeft + panel.right() - font.width(value) - 2, top,
                AWScreenStyle.VALUE, false);

        Rect track = sliderTrack(panel);
        AWScreenStyle.bar(graphics, guiLeft + track.x(), guiTop + track.y() + 3,
                track.width(), 4, fraction, AWScreenStyle.ACCENT_DIM);

        int knob = guiLeft + track.x() + Math.round(track.width() * AWAnim.clamp(fraction));
        AWScreenStyle.knob(graphics, knob, guiTop + track.y(), guiTop + track.y() + 10, AWScreenStyle.ACCENT);
    }

    private void renderSupply(GuiGraphics graphics, float partialTicks) {
        Rect panel = LAYOUT.supply();
        AWScreenStyle.panel(graphics, guiLeft, guiTop, panel);

        int left = guiLeft + panel.x() + 2;
        int top = guiTop + panel.y() + 2;

        boolean enough = data.affordable();
        AWScreenStyle.readout(graphics, font, left, top, panel.width() - 4,
                AWLang.translate("gui.rift_probe.cost").component(),
                AWLang.essence(data.cost()), enough ? AWScreenStyle.VALUE : AWScreenStyle.BAD);

        AWScreenStyle.bar(graphics, left, top + AWLayout.LINE + 3, panel.width() - 4, 5,
                fill.get(partialTicks), enough ? AWScreenStyle.OK : AWScreenStyle.WARN);

        String held = AWLang.essence(data.essence());
        graphics.drawString(font, held, left, top + AWLayout.LINE + 11, AWScreenStyle.LABEL, false);
    }

    /**
     * The ground a sounding found.
     *
     * <p>While one is out, the panel shows how long it has been waiting rather than a picture,
     * because there is nothing yet to draw and an empty frame reads as a failed sounding.
     */
    private void renderReading(GuiGraphics graphics, float partialTicks) {
        Rect panel = LAYOUT.reading();
        AWScreenStyle.panel(graphics, guiLeft, guiTop, panel);

        int left = guiLeft + panel.x();
        int top = guiTop + panel.y();

        if (data.state().busy()) {
            String message = AWLang.translate("gui.rift_probe.reaching").string();
            graphics.drawString(font, message, left + (panel.width() - font.width(message)) / 2,
                    top + panel.height() / 2 - 10, AWScreenStyle.ACCENT, false);
            AWScreenStyle.workingBar(graphics, left + 16, top + panel.height() / 2 + 4,
                    panel.width() - 32, 5, reach.get(partialTicks), AWScreenStyle.ACCENT_DIM,
                    ticksOpen + partialTicks);
            return;
        }

        ProbeSounding sounding = reading;
        if (sounding == null || texture == null) {
            String message = AWLang.translate(data.hasReading()
                    ? "gui.rift_probe.receiving" : "gui.rift_probe.no_reading").string();
            graphics.drawString(font, message, left + (panel.width() - font.width(message)) / 2,
                    top + panel.height() / 2 - 4, AWScreenStyle.LABEL, false);
            return;
        }

        texture.draw(graphics, left + AWLayout.INSET, top + AWLayout.INSET);

        // The fix, pulsing at the middle of its own survey.
        int centreX = left + AWLayout.INSET + AWLayouts.PREVIEW / 2;
        int centreY = top + AWLayout.INSET + AWLayouts.PREVIEW / 2;
        int reachOut = Math.round(AWAnim.pulse(ticksOpen + partialTicks, 34.0F) * 3.0F) + 3;
        graphics.fill(centreX - reachOut, centreY, centreX + reachOut + 1, centreY + 1, 0xFF_FF_FF_FF);
        graphics.fill(centreX, centreY - reachOut, centreX + 1, centreY + reachOut + 1, 0xFF_FF_FF_FF);

        graphics.drawString(font, "N", centreX - 2, top + AWLayout.INSET + 2, 0xFF_FF_FF_FF, true);

        String scale = AWLang.translate("gui.astrolabe.scale", sounding.survey().radius() * 2).string();
        graphics.drawString(font, scale, left, top + panel.height() + 2, AWScreenStyle.LABEL, false);
    }

    private void renderVerdict(GuiGraphics graphics) {
        Rect panel = LAYOUT.verdict();
        AWScreenStyle.panel(graphics, guiLeft, guiTop, panel);

        int left = guiLeft + panel.x() + 2;
        int top = guiTop + panel.y() + 2;
        int width = panel.width() - 4;

        if (!data.hasReading()) {
            // Wrapped rather than cut: this is the one instruction telling a new player what the two
            // controls above are for, and "Pick a direction and dist..." at 133px teaches nothing.
            int line = top;
            for (net.minecraft.util.FormattedCharSequence piece : font.split(
                    AWLang.translate("gui.rift_probe.nothing_yet").component(), width)) {
                graphics.drawString(font, piece, left, line, AWScreenStyle.LABEL, false);
                line += 10;
            }
            return;
        }

        ProbeVerdict verdict = data.verdict();
        int colour = switch (verdict) {
            case CLEAR -> AWScreenStyle.OK;
            case PARTIAL -> AWScreenStyle.WARN;
            case NO_GROUND -> AWScreenStyle.BAD;
        };
        AWScreenStyle.pill(graphics, font, left, top,
                AWLang.translate(verdict.translationKey()).string(), colour);

        String label = data.readingLabel();
        graphics.drawString(font, AWScreenStyle.trim(font, label, width - 4),
                guiLeft + panel.right() - font.width(AWScreenStyle.trim(font, label, width - 4)) - 2,
                top + 2, AWScreenStyle.TITLE, false);

        int line = top + 16;
        line = AWScreenStyle.readout(graphics, font, left, line, width,
                AWLang.translate("gui.astrolabe.ground").component(),
                verdict.usable() ? "y " + data.groundY() : "-", AWScreenStyle.VALUE);
        line = AWScreenStyle.readout(graphics, font, left, line, width,
                AWLang.translate("gui.rift_probe.coverage").component(),
                Math.round(data.coverage() * 100.0F) + "%",
                data.coverage() >= ProbeSounding.THIN_COVERAGE ? AWScreenStyle.VALUE : AWScreenStyle.WARN);
        // Where the ship will come in, from the ground and the slider. "Lowest" because it is where the
        // arrival search starts: blocked there, the ship comes in higher, never lower.
        line = AWScreenStyle.readout(graphics, font, left, line, width,
                AWLang.translate("gui.rift_probe.lowest_arrival").component(),
                verdict.usable() ? "y " + ArrivalHeight.lowestUnderside(data.groundY(), shownHeight()) : "-",
                AWScreenStyle.VALUE);
        // What this reading is *for*, rather than another number about it. Setting a course moves
        // nothing, so this line is the only thing that can tell a player it worked.
        String state;
        int stateColour;
        if (data.isCourse()) {
            state = AWLang.translate("gui.rift_probe.is_course").string();
            stateColour = AWScreenStyle.OK;
        } else if (!data.hasDrive()) {
            state = AWLang.translate("gui.rift_probe.drive_missing").string();
            stateColour = AWScreenStyle.BAD;
        } else if (verdict.usable()) {
            state = AWLang.translate("gui.rift_probe.can_send").string();
            stateColour = AWScreenStyle.LABEL;
        } else {
            state = AWLang.translate("gui.rift_probe.cannot_send").string();
            stateColour = AWScreenStyle.BAD;
        }
        AWScreenStyle.pill(graphics, font, left, line + 2, state, stateColour);
    }

    /** The survey grid is fixed by {@link DestinationSurvey}; the panel is sized to match it. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
