package me.hazch.pvpclient.apollo;

import java.nio.file.Path;
import java.util.List;

import me.hazch.pvpclient.core.config.Option;
import me.hazch.pvpclient.core.module.ClientModule;
import me.hazch.pvpclient.core.module.Feature;
import me.hazch.pvpclient.core.module.FeatureCategory;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.Connection;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Apollo server waypoints, read from protobuf or JSON, on the servers the player turns it on for from the waypoint
 * screen. The list is kept in {@code pvpclient-apollo.json}, as on 1.8.9.
 */
public final class ApolloModule implements ClientModule {

	private static final String FILE = "pvpclient-apollo.json";
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Apollo");

	@Override
	public String id() {
		return "apollo";
	}

	@Override
	public List<Option<?>> options() {
		return ApolloOptions.ALL;
	}

	@Override
	public List<Feature> features() {
		return List.of(Feature.toggle("apollo", "Integración Apollo",
			"Waypoints que envía tu servidor. Actívalo por servidor en la lista (N); te verá como Lunar.",
			FeatureCategory.NETWORK, ApolloOptions.ENABLED));
	}

	@Override
	public void initialize() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve(FILE);
		ApolloSession.install(ApolloServers.load(file, LOGGER));
		ApolloChannels.install();
		ClientPlayConnectionEvents.JOIN.register((listener, sender, minecraft) -> ApolloSession.join(listener, minecraft));
		ClientPlayConnectionEvents.DISCONNECT.register((listener, minecraft) -> {
			// Called from the network thread when the connection drops on its own.
			Connection ended = listener.getConnection();
			minecraft.execute(() -> ApolloSession.left(ended));
		});
		ClientTickEvents.END_CLIENT_TICK.register(ApolloSession::tick);
		LOGGER.info("Apollo module active");
	}
}
