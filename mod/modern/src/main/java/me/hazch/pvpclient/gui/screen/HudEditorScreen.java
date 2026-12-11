package me.hazch.pvpclient.gui.screen;

import com.mojang.blaze3d.platform.InputConstants;
import me.hazch.pvpclient.gui.GuiControls;
import me.hazch.pvpclient.gui.GameGuiTexts;
import me.hazch.pvpclient.gui.render.UiRenderer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import me.hazch.pvpclient.core.hud.ClientHud;
import me.hazch.pvpclient.core.hud.HudGeometry;
import me.hazch.pvpclient.core.hud.HudPlacement;
import me.hazch.pvpclient.core.hud.HudRenderer;
import me.hazch.pvpclient.core.hud.ModuleHudElement;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The HUD editor, over the live game: every shown element with sample content. Left click selects and drags
 * (snapping to guides), dragging a corner or the wheel resizes, a right click opens the element's settings sheet,
 * and a toolbar opens the modules, adds hidden elements, resets and finishes. The layout is saved when the editor
 * closes. Input and state here, drawing in {@link HudEditorView}; element positions are in GUI pixels, the
 * editor's own widgets in real pixels.
 */
public final class HudEditorScreen extends Screen {

	private static final int DIM = 0x6609090B;
	/** How close, in real pixels, an edge or centre must come to a guide to snap to it. */
	private static final float SNAP_PIXELS = 6.0F;
	/** How far, in real pixels, the mouse must move before a click on an element becomes a drag. */
	private static final float DRAG_START_PIXELS = 3.0F;
	private static final float WHEEL_SCALE_STEP = 0.1F;

	/** A corner being dragged: the element as it was when the button went down. */
	private record Resize(ModuleHudElement element, HudResize.Corner corner, HudGeometry.Box start, int width,
			int height, float grabX, float grabY) {
	}

	private final Screen parent;
	private final int toggleKey;
	private final HudEditorView view = new HudEditorView();
	private final Map<String, HudGeometry.Box> boxes = new HashMap<>();
	private String selectedKey;
	private ModuleHudElement dragging;
	private boolean dragStarted;
	private float pressX;
	private float pressY;
	private float grabX;
	private float grabY;
	private float startX;
	private float startY;
	/** Where the dragged element is drawn: follows the mouse between GUI pixels; the placement is rounded. */
	private float dragX;
	private float dragY;
	private HudSnap.Line guideX;
	private HudSnap.Line guideY;
	private boolean snapping = true;
	private boolean addOpen;
	private boolean dialogOpen;
	/** Which side the sheet is on; chosen when it opens, so that it does not jump while the element changes. */
	private boolean dialogOnLeft;
	private float dialogScroll;
	private Resize resize;
	private int guiWidth;
	private int guiHeight;
	private int guiScale = 1;
	private boolean isLeftDown;
	/** The key that opened the editor, while still held: its repeats must not close it again. */
	private boolean isToggleKeyHeld;

	/**
	 * @param parent      shown again on close (null returns to the game)
	 * @param selectedKey element to select at once (from its card), or null
	 * @param toggleKey   key that also closes the editor (the one that opens it), or -1
	 */
	public HudEditorScreen(Screen parent, String selectedKey, int toggleKey) {
		super(Component.literal(GameGuiTexts.HUD_TITLE.get()));
		this.parent = parent;
		this.selectedKey = selectedKey;
		this.toggleKey = toggleKey;
	}

	/** In the game's language when asked (the narrator reads it), not when the screen was made. */
	@Override
	public Component getTitle() {
		return Component.literal(GameGuiTexts.HUD_TITLE.get());
	}

	@Override
	protected void init() {
		ClientHud.setEditing(true);
		isToggleKeyHeld = toggleKey >= 0 && Pointer.isDown(minecraft, toggleKey);
	}

	@Override
	public void removed() {
		dragging = null;
		dragStarted = false;
		resize = null;
		isLeftDown = false;
		ClientHud.setEditing(false);
		ClientHud.save();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Nothing behind: the editor dims the live game itself. */
	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tickDelta) {
		guiWidth = minecraft.getWindow().getGuiScaledWidth();
		guiHeight = minecraft.getWindow().getGuiScaledHeight();
		guiScale = Math.max(1, minecraft.getWindow().getGuiScale());
		int pixelX = Pointer.x(minecraft);
		int pixelY = Pointer.y(minecraft);
		moveDragged(pixelX, pixelY);
		moveResized(pixelX, pixelY);

		graphics.fill(0, 0, guiWidth, guiHeight, DIM);
		boxes.clear();
		for (ModuleHudElement element : ClientHud.elements()) {
			HudPlacement placement = ClientHud.placement(element);
			if (!placement.visible()) {
				continue;
			}
			HudGeometry.Box box = isMoving(element)
				? HudRenderer.drawAt(minecraft, graphics, element, dragX, dragY, placement.scale(),
					placement.anchor().isRight())
				: HudRenderer.draw(minecraft, graphics, element, placement, guiWidth, guiHeight, true);
			if (box != null) {
				boxes.put(element.key(), box);
			}
		}
		if (selectedKey != null && !boxes.containsKey(selectedKey)) {
			selectedKey = null;
			dialogOpen = false;
		}
		// The editor's own widgets go above whatever the elements drew.
		graphics.nextStratum();
		UiRenderer.target(graphics, guiScale);
		view.paint(this, minecraft.getWindow().getWidth(), minecraft.getWindow().getHeight(), pixelX, pixelY, isLeftDown);
		dialogScroll = Math.max(0.0F, Math.min(dialogScroll, view.maxDialogScroll()));
	}

	@Override
	public boolean mouseScrolled(double guiX, double guiY, double amountX, double amountY) {
		int x = Pointer.eventX(minecraft, guiX);
		int y = Pointer.eventY(minecraft, guiY);
		int direction = (int) Math.signum(amountY);
		if (view.overDialog(x, y)) {
			dialogScroll = Math.max(0.0F, Math.min(dialogScroll - direction * view.scrollStep(), view.maxDialogScroll()));
			return true;
		}
		ModuleHudElement target = elementAt(x / (float) guiScale, y / (float) guiScale);
		if (target == null) {
			target = selected();
		}
		if (target != null) {
			rescale(target, ClientHud.placement(target).scale() + direction * WHEEL_SCALE_STEP);
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean isDoubleClick) {
		int x = Pointer.eventX(minecraft, event.x());
		int y = Pointer.eventY(minecraft, event.y());
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && !view.overDialog(x, y)) {
			openSettingsAt(x, y);
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			isLeftDown = true;
			pressLeft(x, y);
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			isLeftDown = false;
		}
		return true;
	}

	private void openSettingsAt(int x, int y) {
		addOpen = false;
		ModuleHudElement hit = elementAt(x / (float) guiScale, y / (float) guiScale);
		if (hit != null) {
			select(hit);
			openDialog(hit);
		} else {
			dialogOpen = false;
		}
	}

	private void pressLeft(int x, int y) {
		if (view.press(x, y)) {
			return;
		}
		addOpen = false;
		// Corners come first: they reach a little outside their element.
		if (startResize(x, y)) {
			return;
		}
		ModuleHudElement hit = elementAt(x / (float) guiScale, y / (float) guiScale);
		select(hit);
		if (hit != null) {
			startDrag(hit, x, y);
		}
	}

	private void startDrag(ModuleHudElement hit, int x, int y) {
		HudGeometry.Box box = boxes.get(hit.key());
		dragging = hit;
		dragStarted = false;
		pressX = x;
		pressY = y;
		grabX = x / (float) guiScale - box.x();
		grabY = y / (float) guiScale - box.y();
		startX = box.x();
		startY = box.y();
		dragX = startX;
		dragY = startY;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == InputConstants.KEY_ESCAPE) {
			escape();
			return true;
		}
		// Not while the mouse holds an element: the same Shift keeps a drag on one axis.
		if (key == toggleKey && !isToggleKeyHeld && dragging == null && resize == null) {
			GuiControls.closedByMenuKey();
			done();
			return true;
		}
		ModuleHudElement selected = selected();
		if (selected != null) {
			editWithKey(selected, key);
		}
		return true;
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (event.key() == toggleKey) {
			isToggleKeyHeld = false;
		}
		return true;
	}

	private void escape() {
		if (addOpen) {
			addOpen = false;
		} else if (dialogOpen) {
			dialogOpen = false;
		} else {
			done();
		}
	}

	private void editWithKey(ModuleHudElement selected, int key) {
		switch (key) {
			case InputConstants.KEY_DELETE -> hide(selected);
			case InputConstants.KEY_UP -> nudge(selected, 0, -1);
			case InputConstants.KEY_DOWN -> nudge(selected, 0, 1);
			case InputConstants.KEY_LEFT -> nudge(selected, -1, 0);
			case InputConstants.KEY_RIGHT -> nudge(selected, 1, 0);
			default -> { }
		}
	}

	/**
	 * Follows the mouse with the dragged element. Hold Ctrl to place it freely, Shift to keep it on one axis.
	 * The element is drawn at the exact position; its stored placement is that position rounded.
	 */
	private void moveDragged(int pixelX, int pixelY) {
		if (dragging == null) {
			return;
		}
		HudGeometry.Box box = boxes.get(dragging.key());
		if (!isLeftDown || box == null) {
			dragging = null;
			dragStarted = false;
			guideX = null;
			guideY = null;
			return;
		}
		if (!dragStarted && Math.hypot(pixelX - pressX, pixelY - pressY) < DRAG_START_PIXELS) {
			return;
		}
		dragStarted = true;
		float left = pixelX / (float) guiScale - grabX;
		float top = pixelY / (float) guiScale - grabY;
		if (Pointer.isShiftDown(minecraft)) {
			if (Math.abs(left - startX) >= Math.abs(top - startY)) {
				top = startY;
			} else {
				left = startX;
			}
		}
		left = clamp(left, guiWidth - box.width());
		top = clamp(top, guiHeight - box.height());
		guideX = null;
		guideY = null;
		if (snapping && !Pointer.isControlDown(minecraft)) {
			List<HudGeometry.Box> others = boxes.entrySet().stream()
				.filter(entry -> !entry.getKey().equals(dragging.key()))
				.map(Map.Entry::getValue)
				.toList();
			float threshold = SNAP_PIXELS / guiScale;
			HudSnap.Result snapX = HudSnap.snap(left, box.width(), HudGuides.vertical(guiWidth, guiHeight, others), threshold);
			HudSnap.Result snapY = HudSnap.snap(top, box.height(), HudGuides.horizontal(guiWidth, guiHeight, others), threshold);
			left = clamp(snapX.start(), guiWidth - box.width());
			top = clamp(snapY.start(), guiHeight - box.height());
			guideX = snapX.line();
			guideY = snapY.line();
		}
		dragX = left;
		dragY = top;
		moveTo(dragging, left, top);
	}

	/** Starts resizing when the pointer is on a corner of the selected element or of the one under it. */
	private boolean startResize(int pixelX, int pixelY) {
		for (ModuleHudElement element : resizable(pixelX, pixelY)) {
			HudGeometry.Box box = boxes.get(element.key());
			HudResize.Corner corner = view.cornerAt(box, guiScale, pixelX, pixelY).orElse(null);
			if (corner != null) {
				select(element);
				float cornerX = corner.isLeft() ? box.x() : box.x() + box.width();
				float cornerY = corner.isTop() ? box.y() : box.y() + box.height();
				resize = new Resize(element, corner, box, HudRenderer.width(element.element()),
					HudRenderer.height(element.element()), cornerX - pixelX / (float) guiScale,
					cornerY - pixelY / (float) guiScale);
				dragX = box.x();
				dragY = box.y();
				return true;
			}
		}
		return false;
	}

	/** The elements whose corners work at a point: the selected one, then the one under the pointer. */
	List<ModuleHudElement> resizable(int pixelX, int pixelY) {
		ModuleHudElement selected = selected();
		ModuleHudElement under = elementAt(pixelX / (float) guiScale, pixelY / (float) guiScale);
		return Stream.of(selected != null && boxes.containsKey(selected.key()) ? selected : null, under)
			.filter(Objects::nonNull)
			.distinct()
			.toList();
	}

	private void moveResized(int pixelX, int pixelY) {
		if (resize == null) {
			return;
		}
		if (!isLeftDown || resize.width() <= 0 || resize.height() <= 0) {
			resize = null;
			return;
		}
		HudResize.Result result = HudResize.of(resize.corner(), resize.start(), resize.width(), resize.height(),
			pixelX / (float) guiScale + resize.grabX(), pixelY / (float) guiScale + resize.grabY(), guiWidth, guiHeight);
		ModuleHudElement element = resize.element();
		HudPlacement placement = ClientHud.placement(element).withScale(result.scale());
		ClientHud.setPlacement(element, HudGeometry.moveTo(placement, result.left(), result.top(), resize.width(),
			resize.height(), guiWidth, guiHeight));
		dragX = result.left();
		dragY = result.top();
	}

	private static float clamp(float value, float max) {
		return Math.max(0, Math.min(value, Math.max(0, max)));
	}

	/** Whether the element follows the mouse, so it is drawn at the exact position rather than the stored one. */
	private boolean isMoving(ModuleHudElement element) {
		return dragStarted && dragging != null && dragging.key().equals(element.key())
			|| resize != null && resize.element().key().equals(element.key());
	}

	private void moveTo(ModuleHudElement element, float left, float top) {
		HudPlacement placement = ClientHud.placement(element);
		ClientHud.setPlacement(element, HudGeometry.moveTo(placement, left, top, HudRenderer.width(element.element()),
			HudRenderer.height(element.element()), guiWidth, guiHeight));
	}

	private void nudge(ModuleHudElement element, int dx, int dy) {
		HudGeometry.Box box = boxes.get(element.key());
		if (box != null) {
			moveTo(element, box.x() + dx, box.y() + dy);
		}
	}

	private ModuleHudElement elementAt(float x, float y) {
		List<ModuleHudElement> elements = ClientHud.elements();
		if (selectedKey != null && boxes.containsKey(selectedKey) && boxes.get(selectedKey).contains(x, y)) {
			return selected();
		}
		for (int i = elements.size() - 1; i >= 0; i--) {
			HudGeometry.Box box = boxes.get(elements.get(i).key());
			if (box != null && box.contains(x, y)) {
				return elements.get(i);
			}
		}
		return null;
	}

	// State and actions for HudEditorView.

	Map<String, HudGeometry.Box> boxes() {
		return boxes;
	}

	int guiScale() {
		return guiScale;
	}

	ModuleHudElement selected() {
		return selectedKey == null ? null : ClientHud.find(selectedKey).orElse(null);
	}

	boolean isDraggingElement() {
		return dragStarted && dragging != null;
	}

	ModuleHudElement dragged() {
		return isDraggingElement() ? dragging : null;
	}

	/** The element being resized, or null. */
	ModuleHudElement resized() {
		return resize == null ? null : resize.element();
	}

	/** The vertical guide the dragged element snapped to, or null. */
	HudSnap.Line guideX() {
		return guideX;
	}

	/** The horizontal guide the dragged element snapped to, or null. */
	HudSnap.Line guideY() {
		return guideY;
	}

	int guiWidth() {
		return guiWidth;
	}

	int guiHeight() {
		return guiHeight;
	}

	boolean snapping() {
		return snapping;
	}

	boolean addOpen() {
		return addOpen;
	}

	float dialogScroll() {
		return dialogScroll;
	}

	List<ModuleHudElement> hidden() {
		return ClientHud.elements().stream().filter(element -> !ClientHud.placement(element).visible()).toList();
	}

	/** Selects an element (null for none); the settings dialog closes unless it is the same element. */
	void select(ModuleHudElement element) {
		String key = element == null ? null : element.key();
		if (key == null || !key.equals(selectedKey)) {
			dialogScroll = 0.0F;
			dialogOpen = false;
		}
		selectedKey = key;
	}

	/** True when the selected element's settings are shown (opened with a right click). */
	boolean dialogOpen() {
		return dialogOpen;
	}

	boolean dialogOnLeft() {
		return dialogOnLeft;
	}

	/** Shows the settings on the half of the screen the element is not in. */
	private void openDialog(ModuleHudElement element) {
		HudGeometry.Box box = boxes.get(element.key());
		dialogOnLeft = box != null && box.x() + box.width() / 2 > guiWidth / 2.0F;
		dialogOpen = true;
	}

	/** Selects the element with this key, if any, when the editor is shown again. */
	void focus(String key) {
		if (key != null) {
			selectedKey = key;
			dialogOpen = false;
			dialogScroll = 0.0F;
		}
	}

	/** The module screen; back to it when the editor was opened from there. */
	void openModules() {
		addOpen = false;
		minecraft.gui.setScreen(parent instanceof ModulesScreen ? parent : new ModulesScreen(this, toggleKey));
	}

	void closeDialog() {
		dialogOpen = false;
	}

	void toggleSnapping() {
		snapping = !snapping;
	}

	void toggleAdd() {
		addOpen = !addOpen;
	}

	void add(ModuleHudElement element) {
		ClientHud.setPlacement(element, ClientHud.placement(element).withVisible(true));
		addOpen = false;
		select(element);
	}

	void hide(ModuleHudElement element) {
		ClientHud.setPlacement(element, ClientHud.placement(element).hidden());
		select(null);
	}

	void center(ModuleHudElement element) {
		HudGeometry.Box box = boxes.get(element.key());
		if (box != null) {
			moveTo(element, (guiWidth - box.width()) / 2, box.y());
		}
	}

	void rescale(ModuleHudElement element, float scale) {
		ElementSettings.rescale(element, scale);
	}

	void resetAll() {
		ClientHud.resetAll();
		select(null);
	}

	void done() {
		minecraft.gui.setScreen(parent);
	}
}
