package me.hazch.pvpclient.nametags;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** {@code /orbit nombres [on|off|verificar]}, a client command that never reaches the server. */
public final class NameTagCommands {
	private NameTagCommands() {
	}

	public static void register() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) -> dispatcher.register(
				ClientCommands.literal("orbit").then(ClientCommands.literal("nombres")
						.executes(command -> report(command.getSource()))
						.then(modeCommand("on", NameTagRendering.Mode.ON))
						.then(modeCommand("off", NameTagRendering.Mode.OFF))
						.then(modeCommand("verificar", NameTagRendering.Mode.VERIFY)))));
	}

	private static LiteralArgumentBuilder<FabricClientCommandSource> modeCommand(String name,
			NameTagRendering.Mode mode) {
		return ClientCommands.literal(name).executes(command -> {
			NameTagRendering.select(mode);
			return report(command.getSource());
		});
	}

	private static int report(FabricClientCommandSource source) {
		NameTagRendering.startReporting();
		// The card may have changed since the last name was drawn.
		NameTagRendering.followSetting();
		source.sendFeedback(Component.literal("Orbit nombres: " + NameTagRendering.status()));
		return Command.SINGLE_SUCCESS;
	}
}
