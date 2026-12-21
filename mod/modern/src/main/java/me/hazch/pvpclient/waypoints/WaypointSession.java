package me.hazch.pvpclient.waypoints;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.Connection;
import net.minecraft.world.level.storage.LevelResource;

/** The waypoints of the world being played. Client thread only. */
public final class WaypointSession {

	private static WaypointStore store;
	private static ClientLevel world;
	private static String context;
	private static OptionalInt worldDimension = OptionalInt.empty();
	private static WaypointBook shownBook;
	private static OptionalInt shownDimension = OptionalInt.empty();
	private static long shownServerVersion;
	private static List<Marker> markers = List.of();
	private static final ServerWaypoints SERVER = new ServerWaypoints();
	private static ServerLink serverLink;

	private WaypointSession() {
	}

	static void install(WaypointStore loaded) {
		store = loaded;
	}

	/** The connected server's waypoints, shown with the player's own. */
	public static ServerWaypoints server() {
		return SERVER;
	}

	public static void offer(ServerLink link) {
		serverLink = link;
	}

	public static Optional<ServerLink> serverLink() {
		return Optional.ofNullable(serverLink);
	}

	/**
	 * Empty outside a world, or in one that nothing tells apart from others. Also called every tick, so the level
	 * left behind is let go once the player is out of the world.
	 */
	public static Optional<String> context(Minecraft minecraft) {
		if (minecraft.level != world) {
			world = minecraft.level;
			context = world == null ? null : contextOfCurrentWorld(minecraft).orElse(null);
			worldDimension = world == null ? OptionalInt.empty() : dimensionOf(world);
		}
		return Optional.ofNullable(context);
	}

	public static WaypointBook book(Minecraft minecraft) {
		context(minecraft);
		return context == null || store == null ? WaypointBook.empty() : store.book(context);
	}

	/** @return false when the change could not be saved; it still applies until the game closes, if it fits */
	public static boolean update(Minecraft minecraft, WaypointBook next) {
		if (store == null) {
			return false;
		}
		return context(minecraft).map(current -> store.put(current, next) && store.save()).orElse(false);
	}

	/**
	 * The number the file keeps for the dimension being played; empty outside the three vanilla ones. A new
	 * dimension always comes with a new level, so it is worked out once per level.
	 */
	public static OptionalInt dimension(Minecraft minecraft) {
		context(minecraft);
		return worldDimension;
	}

	/** Marks where the player stands. */
	public static String addHere(Minecraft minecraft) {
		OptionalInt dimension = dimension(minecraft);
		if (minecraft.player == null || context(minecraft).isEmpty() || dimension.isEmpty()) {
			return WaypointsTexts.CANNOT_SAVE_HERE.get();
		}
		WaypointBook book = book(minecraft);
		if (!book.canAdd()) {
			return WaypointsTexts.PROFILE_FULL.format(book.active());
		}
		int x = minecraft.player.getBlockX();
		int y = minecraft.player.getBlockY();
		int z = minecraft.player.getBlockZ();
		if (!Waypoint.fits(x, y, z)) {
			return WaypointsTexts.TOO_FAR.get();
		}
		Waypoint waypoint = new Waypoint(book.nextName(), x, y, z, dimension.getAsInt(), book.nextColor(), true);
		boolean saved = update(minecraft, book.add(waypoint));
		return (saved ? WaypointsTexts.ADDED : WaypointsTexts.ADDED_NOT_SAVED).format(waypoint.name(), book.active());
	}

	/**
	 * What to draw now: the visible waypoints of the active profile in this dimension, and the server's for the
	 * world it says this is.
	 */
	public static List<Marker> markers(Minecraft minecraft) {
		WaypointBook book = book(minecraft);
		OptionalInt dimension = dimension(minecraft);
		// Books never change and the server's list counts its changes, so this rebuilds only when needed.
		if (book != shownBook || !dimension.equals(shownDimension) || SERVER.version() != shownServerVersion) {
			shownBook = book;
			shownDimension = dimension;
			shownServerVersion = SERVER.version();
			Stream<Marker> own = book.waypoints().stream()
				.filter(waypoint -> waypoint.visible() && dimension.isPresent()
					&& waypoint.dimension() == dimension.getAsInt())
				.map(waypoint -> Marker.aboveBlock(waypoint.name(), waypoint.x(), waypoint.y(), waypoint.z(), waypoint.rgb()));
			markers = Stream.concat(own, SERVER.visibleHere().stream()).toList();
		}
		return markers;
	}

	private static OptionalInt dimensionOf(ClientLevel level) {
		String type = level.dimensionTypeRegistration().unwrapKey().map(key -> key.identifier().toString()).orElse(null);
		return WaypointDimensions.of(level.dimension().identifier().toString(), type);
	}

	private static Optional<String> contextOfCurrentWorld(Minecraft minecraft) {
		IntegratedServer singleplayer = minecraft.getSingleplayerServer();
		if (minecraft.hasSingleplayerServer() && singleplayer != null) {
			// The save folder's name, as 1.8.9 keys singleplayer worlds.
			return WaypointContext.of(true,
				singleplayer.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString(), null);
		}
		return WaypointContext.of(false, null, origin(minecraft).address());
	}

	/** The server being played, as far as its list entry can be trusted to name it. */
	public static ServerOrigin origin(Minecraft minecraft) {
		ServerData entry = minecraft.getCurrentServer();
		ClientPacketListener listener = minecraft.getConnection();
		Connection connection = listener == null ? null : listener.getConnection();
		// getHostString, unlike getHostName, never looks the address up again.
		String remote = connection != null && connection.getRemoteAddress() instanceof InetSocketAddress address
			? address.getHostString() + ":" + address.getPort()
			: null;
		return new ServerOrigin(entry == null ? null : entry.ip, remote, ServerTransfers.isTransferred(connection));
	}
}
