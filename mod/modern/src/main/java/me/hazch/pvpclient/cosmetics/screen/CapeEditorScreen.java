package me.hazch.pvpclient.cosmetics.screen;

import java.io.IOException;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Window;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.lang.LangText;
import me.hazch.pvpclient.cosmetics.CapeFeature;
import me.hazch.pvpclient.cosmetics.CosmeticsOptions;
import me.hazch.pvpclient.cosmetics.CosmeticsTexts;
import me.hazch.pvpclient.cosmetics.cape.CapeFolder;
import me.hazch.pvpclient.cosmetics.cape.CapeFraming;
import me.hazch.pvpclient.cosmetics.cape.CapePreview;
import me.hazch.pvpclient.gui.render.Theme;
import me.hazch.pvpclient.gui.render.UiFonts.Face;
import me.hazch.pvpclient.gui.render.UiRenderer;
import me.hazch.pvpclient.gui.screen.ScreenWidgets;
import me.hazch.pvpclient.gui.screen.ScreenWidgets.Style;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The cape, edited in the game: a preview to drag and zoom, a link to paste and the folder to put files in. Changes
 * apply as they are made; the framing is saved once a drag or a turn of the wheel is over. Laid out in screen pixels.
 */
public final class CapeEditorScreen extends Screen {

	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Cosmetics");

	private static final int PANEL_WIDTH = 660;
	private static final int PANEL_HEIGHT = 520;
	private static final int PANEL_RADIUS = 10;
	private static final int PADDING = 20;
	private static final int HEADER = 62;
	private static final int PREVIEW_WIDTH = 230;
	private static final int PREVIEW_HEIGHT = 368;
	/** What the preview shrinks to at most in a window too short for it. */
	private static final int SMALLEST_PREVIEW_HEIGHT = 80;
	private static final int HINT = 18;
	private static final int COLUMN_GAP = 24;
	private static final int BUTTON = 28;
	private static final int GAP = 8;
	private static final int BUTTON_PADDING = 12;
	private static final int BUTTON_TEXT = 12;
	private static final int SWATCH = 22;
	private static final int OPAQUE = 0xFF000000;
	private static final int[] BACKGROUNDS = {0x000000, 0xFFFFFF, 0x3F3F46, 0xDC2626, 0x2563EB, 0x16A34A};
	/** How long after the last turn of the wheel the cape is made again. */
	private static final long WHEEL_PAUSE_NANOS = 400_000_000;

	private final CapeFeature feature;
	private final Screen parent;
	private final ScreenWidgets ui = new ScreenWidgets(BUTTON_PADDING, BUTTON_TEXT);
	private final PreviewPane pane;
	/** The framing while it is being changed, before it is saved; otherwise null. */
	private CapeFraming draft;
	private long saveAt;
	private boolean isDragging;
	private CapeFraming dragFrom;
	private int dragX;
	private int dragY;
	private int previewX;
	private int previewY;
	private int previewWidth;
	private int previewHeight;
	/** What went wrong with the folder; null when nothing did. */
	private LangText folderProblem;

	public CapeEditorScreen(CapeFeature feature, Screen parent) {
		super(Component.literal(CosmeticsTexts.TITLE.get()));
		this.feature = feature;
		this.parent = parent;
		this.pane = new PreviewPane(feature);
	}

	/** In the game's language when asked (the narrator reads it), not when the screen was made. */
	@Override
	public Component getTitle() {
		return Component.literal(CosmeticsTexts.TITLE.get());
	}

	@Override
	public void removed() {
		saveDraft();
		isDragging = false;
		pane.release();
	}

	/** Nothing behind: the panel dims the game itself. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		Window window = minecraft.getWindow();
		int screenWidth = window.getWidth();
		int screenHeight = window.getHeight();
		int pointerX = (int) (minecraft.mouseHandler.xpos() * screenWidth / Math.max(1, window.getScreenWidth()));
		int pointerY = (int) (minecraft.mouseHandler.ypos() * screenHeight / Math.max(1, window.getScreenHeight()));
		if (pane.refresh()) {
			// Another image: a framing half made for the last one does not apply to it.
			draft = null;
			isDragging = false;
		}
		followDrag(pointerX, pointerY);
		if (draft != null && !isDragging && System.nanoTime() - saveAt >= 0) {
			saveDraft();
		}

		UiRenderer.target(graphics, window.getGuiScale());
		ui.begin(screenWidth, screenHeight, pointerX, pointerY);
		ui.renderer().rect(0, 0, screenWidth, screenHeight, Theme.SCRIM);
		int width = Math.min(ui.px(PANEL_WIDTH), screenWidth);
		int height = Math.min(ui.px(PANEL_HEIGHT), screenHeight);
		int x = (screenWidth - width) / 2;
		int y = (screenHeight - height) / 2;
		ui.renderer().roundRect(x, y, width, height, ui.px(PANEL_RADIUS), ui.hairline(), Theme.BORDER, Theme.BACKGROUND);
		header(x, y, width);

		previewX = x + ui.px(PADDING);
		previewY = y + ui.px(HEADER);
		int footerY = y + height - ui.px(PADDING + BUTTON);
		int room = footerY - previewY - ui.px(2 * GAP + HINT);
		previewHeight = Math.max(ui.px(SMALLEST_PREVIEW_HEIGHT), Math.min(ui.px(PREVIEW_HEIGHT), room));
		// The shape of a cape, 5 by 8, whatever the height.
		previewWidth = previewHeight * 5 / 8;
		pane.draw(ui, framing(), previewX, previewY, previewWidth, previewHeight);
		ui.text(CosmeticsTexts.DRAG_HINT.get(), Face.REGULAR, 11, previewX,
			previewY + previewHeight + ui.px(GAP), ui.px(PREVIEW_WIDTH), Theme.MUTED_FOREGROUND);

		int column = previewX + ui.px(PREVIEW_WIDTH + COLUMN_GAP);
		int columnWidth = x + width - ui.px(PADDING) - column;
		int next = linkSection(column, previewY, columnWidth);
		next = framingSection(column, next, columnWidth);
		fileSection(column, next, columnWidth);
		footer(x, footerY, width);
		ui.end();
	}

	private void header(int x, int y, int width) {
		int left = x + ui.px(PADDING);
		ui.text(CosmeticsTexts.TITLE.get(), Face.SEMIBOLD, 18, left, y + ui.px(14), width, Theme.FOREGROUND);
		ui.text(subtitle(), Face.REGULAR, 12, left, y + ui.px(40), width - ui.px(2 * PADDING), Theme.MUTED_FOREGROUND);
	}

	private String subtitle() {
		return feature.source().map(source -> isLinked(String.valueOf(source.file().getFileName()))
			? CosmeticsTexts.SUBTITLE_LINKED.get()
			: CosmeticsTexts.SUBTITLE_FILE.format(source.file().getFileName()))
			.orElseGet(CosmeticsTexts.SUBTITLE_EMPTY::get);
	}

	private static boolean isLinked(String fileName) {
		return fileName.startsWith(CapeFolder.LINK_PREFIX);
	}

	/** Returns where the next section starts. */
	private int linkSection(int x, int y, int width) {
		ui.text(CosmeticsTexts.FROM_LINK.get(), Face.SEMIBOLD, 13, x, y, width, Theme.FOREGROUND);
		int top = y + ui.px(24);
		boolean isDownloading = feature.download().isRunning();
		String paste = isDownloading ? CosmeticsTexts.DOWNLOADING.get() : CosmeticsTexts.PASTE_LINK.get();
		ui.button(paste, x, top, ui.px(BUTTON), Style.PRIMARY, this::pasteLink);
		int line = top + ui.px(BUTTON + GAP);
		ui.text(CosmeticsTexts.PASTE_HINT.get(), Face.REGULAR, 11, x, line, width, Theme.MUTED_FOREGROUND);
		ui.text(CosmeticsTexts.SITES.get(), Face.REGULAR, 11, x, line + ui.px(16), width, Theme.MUTED_FOREGROUND);
		ui.paragraph(feature.download().status(), Face.MEDIUM, 12, x, line + ui.px(38), width, ui.px(17), 3,
			Theme.FOREGROUND);
		return line + ui.px(92);
	}

	private int framingSection(int x, int y, int width) {
		CapeFraming framing = framing();
		ui.text(CosmeticsTexts.FRAMING.format(framing.zoomPercent()), Face.SEMIBOLD, 13, x, y, width,
			Theme.FOREGROUND);
		int top = y + ui.px(24);
		int left = x;
		left += ui.button("–", left, top, ui.px(BUTTON), Style.OUTLINE, () -> change(framing().zoomedBy(-1))) + ui.px(GAP);
		left += ui.button("+", left, top, ui.px(BUTTON), Style.OUTLINE, () -> change(framing().zoomedBy(1))) + ui.px(GAP);
		left += ui.button(CosmeticsTexts.FILL.get(), left, top, ui.px(BUTTON), Style.OUTLINE,
			() -> change(centered(CapeFraming.FILL)))
			+ ui.px(GAP);
		ui.button(CosmeticsTexts.WHOLE.get(), left, top, ui.px(BUTTON), Style.OUTLINE, () -> {
			CapePreview preview = pane.preview();
			if (preview != null) {
				change(centered(CapeFraming.wholeZoom(preview.sourceWidth(), preview.sourceHeight())));
			}
		});
		int colours = top + ui.px(BUTTON + 14);
		ui.text(CosmeticsTexts.BACKGROUND_HINT.get(), Face.REGULAR, 11, x, colours, width, Theme.MUTED_FOREGROUND);
		swatches(x, colours + ui.px(20), framing);
		return colours + ui.px(20 + SWATCH + 22);
	}

	private void swatches(int x, int y, CapeFraming framing) {
		int size = ui.px(SWATCH);
		for (int rgb : BACKGROUNDS) {
			int left = x;
			x += size + ui.px(GAP);
			int ring = ui.hairline() * 2;
			ui.renderer().roundRect(left - ring, y - ring, size + 2 * ring, size + 2 * ring, ui.px(6),
				rgb == framing.backgroundRgb() ? Theme.FOREGROUND : Theme.BORDER);
			ui.renderer().roundRect(left, y, size, size, ui.px(5), OPAQUE | rgb);
			ui.onClick(left, y, size, size, () -> {
				CapeFraming now = framing();
				change(new CapeFraming(now.zoomPercent(), now.xPercent(), now.yPercent(), rgb));
			});
		}
	}

	private void fileSection(int x, int y, int width) {
		ui.text(CosmeticsTexts.FILES.get(), Face.SEMIBOLD, 13, x, y, width, Theme.FOREGROUND);
		int top = y + ui.px(24);
		int left = x + ui.button(CosmeticsTexts.OPEN_FOLDER.get(), x, top, ui.px(BUTTON), Style.OUTLINE, this::openFolder)
			+ ui.px(GAP);
		boolean hasLinked = feature.source()
			.map(source -> isLinked(String.valueOf(source.file().getFileName())))
			.orElse(false);
		if (hasLinked) {
			ui.button(CosmeticsTexts.REMOVE_LINKED.get(), left, top, ui.px(BUTTON), Style.OUTLINE, this::removeLinked);
		}
		LangText problem = folderProblem;
		ui.text(problem == null ? "" : problem.get(), Face.REGULAR, 11, x, top + ui.px(BUTTON + GAP), width,
			Theme.SNAP);
	}

	/** Whatever keeps the cape from being seen, with the button that fixes it. */
	private void footer(int x, int y, int width) {
		int height = ui.px(BUTTON);
		String closeLabel = CosmeticsTexts.CLOSE.get();
		int close = ui.buttonWidth(closeLabel);
		ui.button(closeLabel, x + width - ui.px(PADDING) - close, y, height, Style.OUTLINE, this::onClose);
		int left = x + ui.px(PADDING);
		int room = width - close - ui.px(3 * PADDING);
		if (!ClientConfig.get(CosmeticsOptions.CAPE)) {
			warning(CosmeticsTexts.CAPE_OFF.get(), CosmeticsTexts.TURN_ON.get(), left, y, room,
				() -> ClientConfig.set(CosmeticsOptions.CAPE, true));
		} else if (!minecraft.options.isModelPartEnabled(PlayerModelPart.CAPE)) {
			warning(CosmeticsTexts.SKIN_CAPE_OFF.get(), CosmeticsTexts.TURN_ON.get(), left, y, room, () -> {
				minecraft.options.setModelPart(PlayerModelPart.CAPE, true);
				minecraft.options.save();
			});
		} else if (!feature.problem().isEmpty()) {
			ui.paragraph(CosmeticsTexts.CANNOT_USE_AS_CAPE.format(feature.problem()), Face.MEDIUM, 12, left, y, room,
				ui.px(16), 2, Theme.SNAP);
		} else {
			ui.text(CosmeticsTexts.LOOK_WITH_F5.get(), Face.REGULAR, 12, left, y + ui.px(7), room,
				Theme.MUTED_FOREGROUND);
		}
	}

	private void warning(String message, String label, int x, int y, int room, Runnable fix) {
		int button = ui.button(label, x, y, ui.px(BUTTON), Style.PRIMARY, fix);
		ui.text(message, Face.MEDIUM, 12, x + button + ui.px(GAP), y + ui.px(7), room - button - ui.px(GAP),
			Theme.SNAP);
	}

	private CapeFraming framing() {
		return draft != null ? draft : feature.framing();
	}

	private CapeFraming centered(int zoom) {
		return new CapeFraming(zoom, CapeFraming.MIDDLE, CapeFraming.MIDDLE, framing().backgroundRgb());
	}

	/** A change made in one go, saved at once. */
	private void change(CapeFraming next) {
		draft = null;
		feature.save(next);
	}

	private void saveDraft() {
		if (draft != null) {
			change(draft);
		}
	}

	private void followDrag(int pointerX, int pointerY) {
		CapePreview preview = pane.preview();
		if (isDragging && preview != null) {
			draft = dragFrom.dragged((double) (pointerX - dragX) / previewWidth,
				(double) (pointerY - dragY) / previewHeight, preview.sourceWidth(), preview.sourceHeight());
		}
	}

	private void pasteLink() {
		saveDraft();
		feature.download().start(minecraft.keyboardHandler.getClipboard());
	}

	private void removeLinked() {
		try {
			CapeFolder.removeLinked(feature.folder());
		} catch (IOException e) {
			LOGGER.warn("Could not remove the image downloaded from a link", e);
			folderProblem = CosmeticsTexts.REMOVE_FAILED;
		}
	}

	/** The game asks the system in the background; a failure only reaches its log. */
	private void openFolder() {
		Blaze3D.openPath(feature.folder());
	}

	@Override
	public boolean mouseScrolled(double x, double y, double amountX, double amountY) {
		if (amountY != 0 && pane.preview() != null && !isDragging) {
			draft = framing().zoomedBy((int) Math.signum(amountY));
			saveAt = System.nanoTime() + WHEEL_PAUSE_NANOS;
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
		if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
			return true;
		}
		int x = toScreenX(event.x());
		int y = toScreenY(event.y());
		if (!ui.press(x, y) && pane.preview() != null && x >= previewX && x < previewX + previewWidth
				&& y >= previewY && y < previewY + previewHeight) {
			isDragging = true;
			dragFrom = framing();
			dragX = x;
			dragY = y;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && isDragging) {
			isDragging = false;
			saveAt = System.nanoTime();
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_ESCAPE) {
			onClose();
		} else if (event.key() == InputConstants.KEY_V && event.hasControlDown()) {
			pasteLink();
		}
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void onClose() {
		minecraft.gui.setScreen(parent);
	}

	/** The screen pixel under a mouse event, whose position comes in GUI units. */
	private int toScreenX(double guiX) {
		Window window = minecraft.getWindow();
		return (int) (guiX * window.getWidth() / Math.max(1, window.getGuiScaledWidth()));
	}

	private int toScreenY(double guiY) {
		Window window = minecraft.getWindow();
		return (int) (guiY * window.getHeight() / Math.max(1, window.getGuiScaledHeight()));
	}
}
