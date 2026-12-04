package me.hazch.pvpclient.gui.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;

import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;

/** One row of a settings sheet, as {@link SettingsForm} draws it. */
sealed interface SheetRow {

	/** The title of a section. */
	record Heading(String text) implements SheetRow {
	}

	/** An explanation under the rows it is about. */
	record Note(String text) implements SheetRow {
	}

	/** A stored option, edited with the control for its type. */
	record Control(Setting setting) implements SheetRow {
	}

	/** A key of a feature: pressing its button waits for the new one. */
	record KeyBind(FeatureKey key) implements SheetRow {
	}

	/**
	 * A slider over something that is not a stored option, such as an element's size.
	 *
	 * @param widest the longest value it can show, so that the column does not move while dragging
	 */
	record Slider(String label, String value, String widest, double fraction, DoubleConsumer onFraction) implements SheetRow {
	}

	String SHARED_HEADING = "General";
	String KEYS_HEADING = "Teclas";

	/** A feature card: its settings, then its keys, under a heading when there is something above them. */
	static List<SheetRow> forFeature(List<Setting> settings, List<FeatureKey> keys) {
		List<SheetRow> rows = new ArrayList<>(plain(settings));
		if (!rows.isEmpty() && !keys.isEmpty()) {
			rows.add(new Heading(KEYS_HEADING));
		}
		keys.forEach(key -> rows.add(new KeyBind(key)));
		return List.copyOf(rows);
	}

	/**
	 * A HUD element: what every element shares, then, under its name, what only it has.
	 *
	 * @param note explains the last of the shared rows; empty for none
	 */
	static List<SheetRow> forElement(String name, Slider size, List<Setting> shared, String note, List<Setting> own) {
		List<SheetRow> rows = new ArrayList<>(shared.size() + own.size() + 4);
		rows.add(new Heading(SHARED_HEADING));
		rows.add(size);
		rows.addAll(plain(shared));
		if (!note.isEmpty()) {
			rows.add(new Note(note));
		}
		List<SheetRow> ownRows = plain(own);
		if (!ownRows.isEmpty()) {
			rows.add(new Heading(name));
			rows.addAll(ownRows);
		}
		return List.copyOf(rows);
	}

	/** A row for each setting that applies right now. */
	static List<SheetRow> plain(List<Setting> settings) {
		return settings.stream().filter(Setting::isShown).<SheetRow>map(Control::new).toList();
	}
}
