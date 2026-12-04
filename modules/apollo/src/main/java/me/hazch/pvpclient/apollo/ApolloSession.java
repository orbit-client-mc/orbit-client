package me.hazch.pvpclient.apollo;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import io.netty.buffer.Unpooled;
import me.hazch.pvpclient.core.config.ClientConfig;
import me.hazch.pvpclient.core.log.ThrottledLogger;
import me.hazch.pvpclient.core.module.ServerRestrictions;
import me.hazch.pvpclient.waypoints.ServerLink;
import me.hazch.pvpclient.waypoints.WaypointSession;
import net.minecraft.client.Minecraft;
import net.minecraft.client.network.handler.ClientPlayNetworkHandler;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.network.packet.c2s.play.CustomPayloadC2SPacket;
import net.minecraft.network.packet.s2c.play.CustomPayloadS2CPacket;
import net.minecraft.text.LiteralText;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * The Apollo side of the current connection. On a listed server the client registers {@code lunar:apollo}, which
 * servers read as Lunar Client, and {@code apollo:json}; that registration is all it ever sends. It never sends a
 * handshake, a Lunar version or a client brand. It reads what the server then sends on both: protobuf on the
 * first, from the official plugin, and JSON on the second. Everything runs on the game thread.
 */
public final class ApolloSession {

	/** Registering this one is how servers detect Apollo; the official plugin then sends protobuf on it. */
	private static final String PROTOBUF_CHANNEL = "lunar:apollo";
	private static final String JSON_CHANNEL = "apollo:json";
	private static final String REGISTER = "REGISTER";
	private static final String UNREGISTER = "UNREGISTER";
	/** The official team view example sends one message a tick, so this leaves room well above that. */
	private static final int BURST = 400;
	private static final int PER_SECOND = 200;
	/** Parsing is what costs: this keeps it to a few hundredths of the game thread. */
	private static final int BYTE_BURST = 1024 * 1024;
	private static final int BYTES_PER_SECOND = 512 * 1024;
	private static final Logger LOGGER = LogManager.getLogger("PvPClient/Apollo");
	private static final ThrottledLogger LOG = new ThrottledLogger(LOGGER);

	private static ApolloServers servers;
	/** The connection {@link #state} belongs to; null when no server has been announced to. */
	private static ClientPlayNetworkHandler connection;
	private static ApolloState state;
	/** Whether the channels are registered on that connection now. */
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
	 * The server accepted the player. A proxy may move them to another backend without this happening again,
	 * so a server behind one should send {@code ResetWaypointsMessage} when a player arrives.
	 */
	public static void join(ClientPlayNetworkHandler handler) {
		if (handler == connection) {
			restart();
		} else {
			forget();
		}
		if (ClientConfig.get(ApolloOptions.ENABLED) && isListed(Minecraft.getInstance())) {
			announce(handler);
		}
	}

	public static void receive(ClientPlayNetworkHandler handler, CustomPayloadS2CPacket packet) {
		String channel = packet.getChannel();
		boolean isProtobuf = PROTOBUF_CHANNEL.equals(channel);
		if (!isAnnounced || handler != connection || !isProtobuf && !JSON_CHANNEL.equals(channel)) {
			return;
		}
		PacketByteBuf data = packet.getData();
		if (data.readableBytes() > ApolloJson.MAX_BYTES) {
			LOG.warn("size", "Dropped an Apollo message of {} bytes", data.readableBytes());
			return;
		}
		if (reported.add(channel)) {
			// Once a connection, so that the log shows whether the server sends anything at all.
			LOGGER.info("The server sends Apollo data on {} (first message: {} bytes)", channel, data.readableBytes());
		}
		if (!byteBudget.take(data.readableBytes())) {
			LOG.warn("rate", "The server sends Apollo messages too fast; some are dropped");
			return;
		}
		byte[] bytes = new byte[data.readableBytes()];
		// Read without moving the reader: others may handle the same packet.
		data.getBytes(data.readerIndex(), bytes);
		// The official plugin sends much that the client does not use: that does not count against the messages.
		if (isProtobuf && !ApolloProto.isUsed(bytes)) {
			return;
		}
		if (!budget.take()) {
			LOG.warn("rate", "The server sends Apollo messages too fast; some are dropped");
			return;
		}
		Optional<ApolloMessage> message = isProtobuf ? ApolloProto.parse(bytes) : ApolloJson.parse(bytes);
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

	public static void left(ClientPlayNetworkHandler handler) {
		if (handler == connection) {
			forget();
		}
	}

	/** Leaving from the menu does not always reach {@link #left}, and the switch can be turned off in game. */
	static void tick(Minecraft minecraft) {
		boolean isEnabled = ClientConfig.get(ApolloOptions.ENABLED);
		boolean wasTurnedOn = isEnabled && !wasEnabled;
		wasEnabled = isEnabled;
		if (connection != null && minecraft.world == null) {
			forget();
		} else if (!isEnabled) {
			withdraw();
		} else if (wasTurnedOn && minecraft.getNetworkHandler() != null && isListed(minecraft)) {
			announce(minecraft.getNetworkHandler());
		}
	}

	private static boolean isListed(Minecraft minecraft) {
		return WaypointSession.context(minecraft).filter(servers::contains).isPresent();
	}

	/** Registers the channels. A connection that had them withdrawn keeps what its server said before. */
	private static void announce(ClientPlayNetworkHandler handler) {
		if (handler != connection) {
			forget();
			connection = handler;
			state = new ApolloState(WaypointSession.server());
			budget = new MessageBudget(BURST, PER_SECOND, System::nanoTime);
			byteBudget = new MessageBudget(BYTE_BURST, BYTES_PER_SECOND, System::nanoTime);
		}
		if (!isAnnounced) {
			isAnnounced = true;
			send(handler, REGISTER);
		}
	}

	/** Takes the channels back. What the server forbade holds until the connection ends. */
	private static void withdraw() {
		if (isAnnounced) {
			isAnnounced = false;
			send(connection, UNREGISTER);
			state.withdraw();
		}
	}

	private static void send(ClientPlayNetworkHandler handler, String action) {
		byte[] channels = (PROTOBUF_CHANNEL + '\0' + JSON_CHANNEL).getBytes(StandardCharsets.UTF_8);
		handler.sendPacket(new CustomPayloadC2SPacket(action, new PacketByteBuf(Unpooled.wrappedBuffer(channels))));
	}

	/**
	 * Accepted again on the same connection, as a proxy may do when it changes backend: all the server said is
	 * dropped and the channels are registered anew. The budgets stay, and so does what was already logged and
	 * told, so repeating this gives a server no fresh allowance.
	 */
	private static void restart() {
		dropServerState();
		state = new ApolloState(WaypointSession.server());
		isAnnounced = false;
	}

	/** Drops all that came from the server and gives the player's options back. */
	private static void forget() {
		dropServerState();
		reported.clear();
		connection = null;
		state = null;
		isAnnounced = false;
	}

	private static void dropServerState() {
		if (state != null) {
			state.close();
		}
		WaypointSession.server().clear();
		ServerRestrictions.set(Set.of());
	}

	private static void applyRestrictions() {
		boolean noHitDelayRemoval = state.forbidsHitDelayRemoval();
		ServerRestrictions.set(noHitDelayRemoval ? Set.of(ServerRestrictions.HIT_DELAY_REMOVAL) : Set.of());
		if (noHitDelayRemoval && reported.add(ServerRestrictions.HIT_DELAY_REMOVAL)) {
			tell("El servidor no permite «Quitar retraso de golpe»: queda sin efecto mientras estés aquí.");
		}
		for (String restriction : state.unenforced()) {
			if (reported.add(restriction)) {
				tell("El servidor pide «" + restriction + "» y este cliente todavía no lo aplica.");
			}
		}
	}

	private static void tell(String message) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.gui != null) {
			minecraft.gui.getChat().addMessage(new LiteralText("§7[Apollo] §f" + message));
		}
	}

	/** The waypoint screen's button that turns Apollo on or off for the server being played. */
	private static final class Link implements ServerLink {

		@Override
		public Optional<String> label(Minecraft minecraft) {
			if (!ClientConfig.get(ApolloOptions.ENABLED) || minecraft.isSingleplayer()) {
				return Optional.empty();
			}
			return WaypointSession.context(minecraft)
				.map(context -> servers.contains(context) ? "Apollo: activado aquí" : "Activar Apollo aquí");
		}

		@Override
		public String press(Minecraft minecraft) {
			Optional<String> context = WaypointSession.context(minecraft);
			if (context.isEmpty()) {
				return "";
			}
			boolean enable = !servers.contains(context.get());
			boolean saved = servers.set(context.get(), enable);
			if (!enable) {
				withdraw();
				return saved ? "Apollo desactivado en este servidor."
					: "Apollo desactivado, pero no se pudo guardar.";
			}
			if (!saved) {
				return "No se pudo añadir el servidor a la lista de Apollo.";
			}
			if (minecraft.getNetworkHandler() != null) {
				announce(minecraft.getNetworkHandler());
			}
			return "Apollo activado: este servidor te verá como Lunar Client.";
		}
	}
}
