package me.hazch.pvpclient.gui.screen;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.hud.RainbowSync;
import me.hazch.pvpclient.core.module.Setting;
import org.junit.jupiter.api.Test;

class RainbowRowsTest {

	private static final Setting SHOWN = Setting.of(Option.bool("hud", "a", true), "A");
	private static final Setting HIDDEN = Setting.of(Option.bool("hud", "b", true), "B").shownWhen(() -> false);

	@Test
	void aSettingThatDoesNotApplyHasNoRow() {
		assertThat(SheetRow.plain(List.of(SHOWN, HIDDEN))).containsExactly(new SheetRow.Control(SHOWN));
	}

	@Test
	void aNoteGoesAtTheEndOfTheGeneralSection() {
		SheetRow.Slider size = new SheetRow.Slider("Tamaño", "1", "3", 0, fraction -> { });

		List<SheetRow> rows = SheetRow.forElement("FPS", size, List.of(SHOWN, HIDDEN), "Nota", List.of(SHOWN));

		assertThat(rows).containsExactly(new SheetRow.Heading("General"), size, new SheetRow.Control(SHOWN),
			new SheetRow.Note("Nota"), new SheetRow.Heading("FPS"), new SheetRow.Control(SHOWN));
	}

	@Test
	void aSectionWithNothingShownHasNoHeading() {
		SheetRow.Slider size = new SheetRow.Slider("Tamaño", "1", "3", 0, fraction -> { });

		List<SheetRow> rows = SheetRow.forElement("FPS", size, List.of(), "", List.of(HIDDEN));

		assertThat(rows).containsExactly(new SheetRow.Heading("General"), size);
	}

	@Test
	void aGroupSaysWhichElementsMoveWithThisOne() {
		assertThat(RainbowNote.of(RainbowSync.GROUP_A, List.of("Reloj", "Memoria")))
			.isEqualTo("Sincronizado con: Reloj, Memoria.");
	}

	@Test
	void aGroupOfOneSaysHowToSyncAnotherElement() {
		assertThat(RainbowNote.of(RainbowSync.GROUP_B, List.of()))
			.isEqualTo("Pon otro elemento en Grupo B para sincronizarlos.");
	}

	@Test
	void globalWarnsThatItChangesEveryElementInGlobal() {
		assertThat(RainbowNote.of(RainbowSync.GLOBAL, List.of("Reloj")))
			.isEqualTo("Estos ajustes valen para todos los elementos en Global.");
	}

	@Test
	void individualNeedsNoNote() {
		assertThat(RainbowNote.of(RainbowSync.INDIVIDUAL, List.of())).isEmpty();
	}
}
