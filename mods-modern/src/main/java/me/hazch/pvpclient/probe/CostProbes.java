package me.hazch.pvpclient.probe;

import java.util.LinkedHashMap;
import java.util.Map;

import me.hazch.pvpclient.measure.MeasureTarget;

/**
 * What the meter can leave out to learn its cost. "On" is the side without the work, so "faster on by 0.5 ms" reads
 * as "it costs 0.5 ms". The first two change what is on screen while they run; the third must not.
 */
public final class CostProbes {

	/** The whole in-game HUD: hotbar, chat, scoreboard, boss bars... */
	public static final CostProbe HUD = new CostProbe("coste del HUD (encendido = sin HUD)",
			"Veces que se preparó el HUD");
	/** Every entity name, as the name tag cache leaves it. */
	public static final CostProbe NAMES = new CostProbe("coste de dibujar los nombres (encendido = sin nombres)",
			"Dibujos de nombres");
	/** Armor stands with nothing to draw but their name: see {@link BareStands}. */
	public static final CostProbe BARE_STANDS = new CostProbe(
			"atajo para soportes de armadura sin nada que dibujar (encendido = con atajo)",
			"Soportes invisibles y sin equipo");

	private CostProbes() {
	}

	/** By the word that names each one in {@code /orbit medir}. */
	public static Map<String, MeasureTarget> targets() {
		Map<String, MeasureTarget> targets = new LinkedHashMap<>();
		targets.put("coste-hud", HUD);
		targets.put("coste-nombres", NAMES);
		targets.put("soportes", BARE_STANDS);
		return targets;
	}
}
