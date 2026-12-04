package me.hazch.pvpclient.measure;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** {@code /orbit medir <what> [seconds]} and {@code /orbit medir parar}; they never reach the server. */
public final class MeterCommands {

	private static final int DEFAULT_SECONDS = 60;
	/** Eight pairs of two-second stretches take 32 seconds; below that there is never a verdict. */
	private static final int MIN_SECONDS = 40;
	private static final int MAX_SECONDS = 300;

	private MeterCommands() {
	}

	/** @param targets what can be measured, by the word that names it in the command */
	public static void register(Map<String, MeasureTarget> targets) {
		Map<String, MeasureTarget> all = new LinkedHashMap<>();
		all.put("control", new ControlTarget());
		all.putAll(targets);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> {
			LiteralArgumentBuilder<FabricClientCommandSource> measure = ClientCommands.literal("medir")
					.then(ClientCommands.literal("parar").executes(command -> stop(command.getSource())));
			all.forEach((word, target) -> measure.then(targetCommand(word, target)));
			dispatcher.register(ClientCommands.literal("orbit").then(measure));
		});
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> targetCommand(String word, MeasureTarget target) {
		return ClientCommands.literal(word)
				.executes(command -> start(command.getSource(), target, DEFAULT_SECONDS))
				.then(ClientCommands.argument("segundos", IntegerArgumentType.integer(MIN_SECONDS, MAX_SECONDS))
						.executes(command -> start(command.getSource(), target,
								IntegerArgumentType.getInteger(command, "segundos"))));
	}

	private static int start(FabricClientCommandSource source, MeasureTarget target, int seconds) {
		String answer = FrameMeter.start(target, seconds)
				? "Orbit: midiendo " + target.label() + " durante " + seconds + " s. Quédate en la misma escena; "
						+ "el tiempo con un menú abierto o fuera de la ventana no cuenta."
				: "Orbit: ya hay una medición en marcha. Para pararla: /orbit medir parar";
		source.sendFeedback(Component.literal(answer));
		return Command.SINGLE_SUCCESS;
	}

	private static int stop(FabricClientCommandSource source) {
		source.sendFeedback(Component.literal(
				FrameMeter.stop() ? "Orbit: medición parada, sin resultado." : "Orbit: no hay ninguna medición."));
		return Command.SINGLE_SUCCESS;
	}
}
