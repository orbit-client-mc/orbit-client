package me.hazch.pvpclient.gui.screen;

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
import net.minecraft.client.gui.GuiElement;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.render.Window;
import org.lwjgl.input.Mouse;

/**
 * The HUD editor, over the live game: every shown element with sample content. Left click selects and drags
 * (snapping to guides), dragging a corner or the wheel resizes, a right click opens the element's settings sheet,
 * and a toolbar opens the modules, adds hidden elements, resets and finishes. The layout is saved when the editor
 * closes. Input and state here, drawing in {@link HudEditorView}; element positions are in GUI pixels, the
 * editor's own widgets in real pixels.
 */
public final class HudEditorScreen extends Screen {

	private static final int KEY_ESCAPE = 1;
	private static final int KEY_DELETE = 211;
	private static final int KEY_UP = 200;
	private static final int KEY_DOWN = 208;
	private static final int KEY_LEFT = 203;
	private static final int KEY_RIGHT = 205;
	private static final int LEFT_BUTTON = 0;
	private static final int RIGHT_BUTTON = 1;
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

	/**
	 * @param parent      shown again on close (null returns to the game)
	 * @param selectedKey element to select at once (from its card), or null
	 * @param toggleKey   key that also closes the editor (the one that opens it), or -1
	 */
	public HudEditorScreen(Screen parent, String selectedKey, int toggleKey) {
		this.parent = parent;
		this.selectedKey = selectedKey;
		this.toggleKey = toggleKey;
	}

	@Override
	public void init() {
		ClientHud.setEditing(true);
	}

	@Override
	public void removed() {
		dragging = null;
		dragStarted = false;
		resize = null;
		ClientHud.setEditing(false);
		ClientHud.save();
	}

	@Override
	public boolean shouldPauseGame() {
		return false;
	}

	@Override
	public void render(int mouseX, int mouseY, float tickDelta) {
		Window window = new Window(minecraft);
		guiWidth = window.getWidth();
		guiHeight = window.getHeight();
		guiScale = Math.max(1, window.getScale());
		int pixelX = Mouse.getX();
		int pixelY = minecraft.height - Mouse.getY() - 1;
		moveDragged(pixelX, pixelY);
		moveResized(pixelX, pixelY);

		GuiElement.fill(0, 0, guiWidth, guiHeight, DIM);
		boxes.clear();
		for (ModuleHudElement element : ClientHud.elements()) {
			HudPlacement placement = ClientHud.placement(element);
			if (!placement.visible()) {
				continue;
			}
			HudGeometry.Box box = isMoving(element)
				? HudRenderer.drawAt(minecraft, element, dragX, dragY, placement.scale(), placement.anchor().isRight())
				: HudRenderer.draw(minecraft, element, placement, guiWidth, guiHeight, true);
			if (box != null) {
				boxes.put(element.key(), box);
			}
		}
		if (selectedKey != null && !boxes.containsKey(selectedKey)) {
			selectedKey = null;
			dialogOpen = false;
		}
		view.paint(this, minecraft.width, minecraft.height, pixelX, pixelY, Mouse.isButtonDown(LEFT_BUTTON));
		dialogScroll = Math.max(0.0F, Math.min(dialogScroll, view.maxDialogScroll()));
	}

	@Override
	public void handleMouse() {
		int x = Mouse.getEventX();
		int y = minecraft.height - Mouse.getEventY() - 1;
		int wheel = Mouse.getEventDWheel();
		if (wheel != 0) {
			if (view.overDialog(x, y)) {
				dialogScroll = Math.max(0.0F, Math.min(dialogScroll - Integer.signum(wheel) * view.scrollStep(),
					view.maxDialogScroll()));
			} else {
				ModuleHudElement target = elementAt(x / (float) guiScale, y / (float) guiScale);
				if (target == null) {
					target = selected();
				}
				if (target != null) {
					rescale(target, ClientHud.placement(target).scale() + Integer.signum(wheel) * WHEEL_SCALE_STEP);
				}
			}
		}
		if (Mouse.getEventButtonState() && Mouse.getEventButton() == RIGHT_BUTTON && !view.overDialog(x, y)) {
			addOpen = false;
			ModuleHudElement hit = elementAt(x / (float) guiScale, y / (float) guiScale);
			if (hit != null) {
				select(hit);
				openDialog(hit);
			} else {
				dialogOpen = false;
			}
		}
		if (Mouse.getEventButtonState() && Mouse.getEventButton() == LEFT_BUTTON && !view.press(x, y)) {
			addOpen = false;
			// Corners come first: they reach a little outside their element.
			if (startResize(x, y)) {
				return;
			}
			ModuleHudElement hit = elementAt(x / (float) guiScale, y / (float) guiScale);
			select(hit);
			if (hit != null) {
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
		}
	}

	@Override
	protected void keyPressed(char chr, int key) {
		if (key == KEY_ESCAPE) {
			if (addOpen) {
				addOpen = false;
			} else if (dialogOpen) {
				dialogOpen = false;
			} else {
				done();
			}
			return;
		}
		// Not while the mouse holds an element: the same Shift keeps a drag on one axis.
		if (key == toggleKey && dragging == null && resize == null) {
			done();
			return;
		}
		ModuleHudElement selected = selected();
		if (selected == null) {
			return;
		}
		switch (key) {
			case KEY_DELETE -> hide(selected);
			case KEY_UP -> nudge(selected, 0, -1);
			case KEY_DOWN -> nudge(selected, 0, 1);
			case KEY_LEFT -> nudge(selected, -1, 0);
			case KEY_RIGHT -> nudge(selected, 1, 0);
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
		if (!Mouse.isButtonDown(LEFT_BUTTON) || box == null) {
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
		if (isShiftDown()) {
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
		if (snapping && !isControlDown()) {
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
		if (!Mouse.isButtonDown(LEFT_BUTTON) || resize.width() <= 0 || resize.height() <= 0) {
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

	boolean isDragging() {
		return dragStarted && dragging != null;
	}

	ModuleHudElement dragged() {
		return isDragging() ? dragging : null;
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
		minecraft.openScreen(parent instanceof ModulesScreen ? parent : new ModulesScreen(this, toggleKey));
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
		minecraft.openScreen(parent);
	}
}
