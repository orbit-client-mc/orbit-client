package me.hazch.pvpclient.apollo;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.log.ThrottledLogger;
import me.hazch.pvpclient.core.module.ServerRestrictions;
import me.hazch.pvpclient.waypoints.ServerLink;
import me.hazch.pvpclient.waypoints.WaypointSession;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The Apollo side of the current connection. On a listed server the client listens on {@code lunar:apollo}, which
 * servers read as Lunar Client, and {@code apollo:json}; the channel registration Fabric sends for that is all it
 * ever says. It never sends a handshake, a Lunar version or a client brand. It reads what the server then sends on
 * both: protobuf on the first, from the official plugin, and JSON on the second. Everything runs on the client
 * thread.
 */
public final class ApolloSession {

	/** The official team view example sends one message a tick, so this leaves room well above that. */
	private static final int BURST = 400;
	private static final int PER_SECOND = 200;
	/** Parsing is what costs: this keeps it to a few hundredths of the game thread. */
	private static final int BYTE_BURST = 1024 * 1024;
	private static final int BYTES_PER_SECOND = 512 * 1024;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Apollo");
	private static final ThrottledLogger LOG = new ThrottledLogger(LOGGER);

	private static ApolloServers servers;
	/**
	 * The network connection {@link #state} and the budgets belong to; null when no server has been announced to.
	 * A proxy may move the player to another backend on it, through a new play listener: the budgets stay.
	 */
	private static Connection connection;
	/** The play listener the receivers were added to. */
	private static ClientPacketListener listener;
	private static ApolloState state;
	/** Whether the channels are registered on that listener now. */
	private static boolean isAnnounced;
	private static boolean wasEnabled;
	private static MessageBudget budget;
	private static MessageBudget byteBudget;
	private static final Set<String> reported = new HashSet<>();

	private ApolloSession() {
	}

	static void install(ApolloServers loaded) {
		servers = loaded;
		wasEnabled = ClientConfig.get(ApolloOptions.ENABLED);
		WaypointSession.offer(new Link());
	}

	/**
	 * The server accepted the player, before the client tells it its channels: listening now rides on that first
	 * registration. A server behind a proxy should send {@code ResetWaypointsMessage} when a player arrives.
	 */
	static void join(ClientPacketListener joined, Minecraft minecraft) {
		if (joined.getConnection() == connection) {
			restart();
		} else {
			forget();
		}
		if (ClientConfig.get(ApolloOptions.ENABLED) && isListed(minecraft)) {
			announce(joined);
		}
	}

	/** The receiver of both channels; Fabric calls it on the client thread. */
	static void receive(CustomPacketPayload payload, ClientPlayNetworking.Context context) {
		if (!(payload instanceof ApolloPayload message) || !isAnnounced
				|| context.client().getConnection() != listener) {
			return;
		}
		String channel = message.type().id().toString();
		if (message.isOversized()) {
			LOG.warn("size", "Dropped an Apollo message of {} bytes", message.size());
			return;
		}
		if (reported.add(channel)) {
			// Once a connection, so that the log shows whether the server sends anything at all.
			LOGGER.info("The server sends Apollo data on {} (first message: {} bytes)", channel, message.size());
		}
		if (!byteBudget.take(message.size())) {
			LOG.warn("rate", "The server sends Apollo messages too fast; some are dropped");
			return;
		}
		boolean isProtobuf = message.type().equals(ApolloChannels.PROTOBUF);
		// The official plugin sends much that the client does not use: that does not count against the messages.
		if (isProtobuf && !ApolloProto.isUsed(message.data())) {
			return;
		}
		if (!budget.take()) {
			LOG.warn("rate", "The server sends Apollo messages too fast; some are dropped");
			return;
		}
		apply(isProtobuf ? ApolloProto.parse(message.data()) : ApolloJson.parse(message.data()));
	}

	/** The connection ended. Fabric may say so from the network thread, so the caller moves it to the client's. */
	static void left(Connection ended) {
		if (ended == connection) {
			forget();
		}
	}

	/** The switch can be turned off in game, and leaving from the menu does not always reach {@link #left}. */
	static void tick(Minecraft minecraft) {
		boolean isEnabled = ClientConfig.get(ApolloOptions.ENABLED);
		boolean wasTurnedOn = isEnabled && !wasEnabled;
		wasEnabled = isEnabled;
		if (connection != null && !connection.isConnected()) {
			forget();
		} else if (!isEnabled) {
			withdraw(minecraft);
		} else if (wasTurnedOn && minecraft.getConnection() != null && isListed(minecraft)) {
			announce(minecraft.getConnection());
		}
	}

	private static void apply(Optional<ApolloMessage> message) {
		if (message.isEmpty()) {
			LOG.warn("unread", "Ignored an Apollo message that is broken or of a kind this client does not use");
			return;
		}
		String kind = message.get().getClass().getSimpleName();
		if (!state.apply(message.get())) {
			LOG.warn("refused", "Ignored {}: its module is not enabled or there is no room", kind);
		} else if (reported.add(kind)) {
			LOGGER.info("Apollo: first {} from the server applied", kind);
		}
		if (message.get() instanceof ApolloMessage.ModuleSettings) {
			applyRestrictions();
		}
	}

	/** A server that transfers the player cannot pass on the opt-in its own list entry has. */
	private static boolean isListed(Minecraft minecraft) {
		return WaypointSession.origin(minecraft).keepsPlayerChoices()
			&& WaypointSession.context(minecraft).filter(servers::contains).isPresent();
	}

	/** Registers the channels. A connection that had them withdrawn keeps what its server said before. */
	private static void announce(ClientPacketListener current) {
		if (current.getConnection() != connection) {
			forget();
			connection = current.getConnection();
			state = new ApolloState(WaypointSession.server());
			budget = new MessageBudget(BURST, PER_SECOND, System::nanoTime);
			byteBudget = new MessageBudget(BYTE_BURST, BYTES_PER_SECOND, System::nanoTime);
		}
		listener = current;
		if (!isAnnounced && connection.isConnected()) {
			isAnnounced = true;
			ApolloChannels.listen(ApolloSession::receive);
		}
	}

	/** Takes the channels back. What the server forbade holds until the connection ends. */
	private static void withdraw(Minecraft minecraft) {
		if (!isAnnounced) {
			return;
		}
		isAnnounced = false;
		if (minecraft.getConnection() == listener && connection.isConnected()) {
			ApolloChannels.stopListening();
		} else {
			ApolloChannels.forget();
		}
		state.withdraw();
	}

	/**
	 * Accepted again on the same connection, as a proxy does when it changes backend: all the server said is
	 * dropped and the channels are registered anew on the new listener. The budgets stay, and so does what was
	 * already logged and told, so repeating this gives a server no fresh allowance.
	 */
	private static void restart() {
		dropServerState();
		state = new ApolloState(WaypointSession.server());
		isAnnounced = false;
		listener = null;
		ApolloChannels.forget();
	}

	/** Drops all that came from the server and gives the player's options back. */
	private static void forget() {
		dropServerState();
		reported.clear();
		connection = null;
		listener = null;
		state = null;
		isAnnounced = false;
		ApolloChannels.forget();
	}

	private static void dropServerState() {
		if (state != null) {
			state.close();
		}
		WaypointSession.server().clear();
		ServerRestrictions.set(Set.of());
	}

	/**
	 * The restriction is recorded for whatever obeys it. This client has no "Quitar retraso de golpe" yet, so unlike
	 * 1.8.9 it does not tell the player that the server turned it off.
	 */
	private static void applyRestrictions() {
		ServerRestrictions.set(state.forbidsHitDelayRemoval() ? Set.of(ServerRestrictions.HIT_DELAY_REMOVAL) : Set.of());
		for (String restriction : state.unenforced()) {
			if (reported.add(restriction)) {
				tell(ApolloTexts.UNENFORCED_RULE.format(restriction));
			}
		}
	}

	private static void tell(String message) {
		Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.literal("§7[Apollo] §f" + message));
	}

	/** The waypoint screen's button that turns Apollo on or off for the server being played. */
	private static final class Link implements ServerLink {

		@Override
		public Optional<String> label(Minecraft minecraft) {
			if (!ClientConfig.get(ApolloOptions.ENABLED) || minecraft.hasSingleplayerServer()
					|| !WaypointSession.origin(minecraft).keepsPlayerChoices()) {
				return Optional.empty();
			}
			return WaypointSession.context(minecraft)
				.map(context -> servers.contains(context) ? ApolloTexts.ON_HERE.get() : ApolloTexts.TURN_ON_HERE.get());
		}

		@Override
		public String press(Minecraft minecraft) {
			Optional<String> context = WaypointSession.context(minecraft);
			if (context.isEmpty() || !WaypointSession.origin(minecraft).keepsPlayerChoices()) {
				return "";
			}
			boolean enable = !servers.contains(context.get());
			boolean saved = servers.set(context.get(), enable);
			if (!enable) {
				withdraw(minecraft);
				return saved ? ApolloTexts.TURNED_OFF.get() : ApolloTexts.TURNED_OFF_NOT_SAVED.get();
			}
			if (!saved) {
				return ApolloTexts.NOT_ADDED.get();
			}
			if (minecraft.getConnection() != null) {
				announce(minecraft.getConnection());
			}
			return ApolloTexts.TURNED_ON.get();
		}
	}
}
