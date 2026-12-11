package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.FeatureKey;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class SheetRowTest {

	private static final Setting BACKGROUND = Setting.of(Option.bool("hud", "background", false), "Fondo");
	private static final Setting FORMAT = Setting.of(Option.bool("hud", "format", false), "Formato");
	private static final SheetRow.Slider SCALE = new SheetRow.Slider("Tamaño", "1.00×", "3.00×", 0.2, fraction -> {
	});

	private static List<String> describe(List<SheetRow> rows) {
		return rows.stream().map(row -> switch (row) {
			case SheetRow.Heading heading -> "# " + heading.text();
			case SheetRow.Control control -> control.setting().label();
			case SheetRow.Slider slider -> slider.label();
			case SheetRow.Note note -> note.text();
			case SheetRow.KeyBind bind -> bind.key().label();
		}).toList();
	}

	@Test
	void anElementShowsWhatEveryElementSharesBeforeItsOwnOptions() {
		List<SheetRow> rows = SheetRow.forElement("Contador de FPS", SCALE, List.of(BACKGROUND), "", List.of(FORMAT));

		assertThat(describe(rows)).containsExactly("# General", "Tamaño", "Fondo", "# Contador de FPS", "Formato");
	}

	@Test
	void anElementWithoutOptionsOfItsOwnHasNoSecondSection() {
		List<SheetRow> rows = SheetRow.forElement("Ping", SCALE, List.of(BACKGROUND), "", List.of());

		assertThat(describe(rows)).containsExactly("# General", "Tamaño", "Fondo");
	}

	@Test
	void aFeatureListsItsSettingsWithoutHeadings() {
		assertThat(describe(SheetRow.plain(List.of(FORMAT, BACKGROUND)))).containsExactly("Formato", "Fondo");
	}

	@Test
	void aFeaturesKeysComeAfterItsSettingsUnderTheirOwnHeading() {
		FeatureKey open = new FeatureKey("open", "Abrir", () -> null);

		assertThat(describe(SheetRow.forFeature(List.of(FORMAT), List.of(open))))
			.containsExactly("Formato", "# Teclas", "Abrir");
	}

	@Test
	void aFeatureWithOnlyKeysHasNoHeading() {
		FeatureKey open = new FeatureKey("open", "Abrir", () -> null);

		assertThat(describe(SheetRow.forFeature(List.of(), List.of(open)))).containsExactly("Abrir");
		assertThat(describe(SheetRow.forFeature(List.of(FORMAT), List.of()))).containsExactly("Formato");
	}
}
