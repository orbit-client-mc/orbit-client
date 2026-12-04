package me.hazch.pvpclient.waypoints;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.options.ServerListEntry;
import net.minecraft.client.world.ClientWorld;

/** The waypoints of the world being played. Render thread only. */
public final class WaypointSession {

	private static WaypointStore store;
	private static ClientWorld world;
	private static String context;
	private static WaypointBook shownBook;
	private static int shownDimension;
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

	/** Empty outside a world, or in one that nothing tells apart from others. */
	public static Optional<String> context(Minecraft minecraft) {
		if (minecraft.world != world) {
			world = minecraft.world;
			context = world == null ? null : contextOfCurrentWorld(minecraft).orElse(null);
		}
		return Optional.ofNullable(context);
	}

	public static WaypointBook book(Minecraft minecraft) {
		context(minecraft);
		return context == null ? WaypointBook.empty() : store.book(context);
	}

	/** @return false when the change could not be saved; it still applies until the game closes, if it fits */
	public static boolean update(Minecraft minecraft, WaypointBook next) {
		return context(minecraft).map(current -> store.put(current, next) && store.save()).orElse(false);
	}

	/** Marks where the player stands. */
	public static String addHere(Minecraft minecraft) {
		if (minecraft.player == null || context(minecraft).isEmpty()) {
			return "Aquí no se pueden guardar waypoints.";
		}
		WaypointBook book = book(minecraft);
		if (!book.canAdd()) {
			return "El perfil «" + book.active() + "» ya está lleno.";
		}
		int x = floor(minecraft.player.x);
		int y = floor(minecraft.player.y);
		int z = floor(minecraft.player.z);
		if (!Waypoint.fits(x, y, z)) {
			return "Estás demasiado lejos para guardar un waypoint aquí.";
		}
		Waypoint waypoint = new Waypoint(book.nextName(), x, y, z, minecraft.world.dimension.getId(),
			book.nextColor(), true);
		boolean saved = update(minecraft, book.add(waypoint));
		return waypoint.name() + " añadido en «" + book.active() + "»."
			+ (saved ? "" : " No se pudo guardar.");
	}

	/**
	 * What to draw now: the visible waypoints of the active profile in this dimension, and the server's for the
	 * world it says this is.
	 */
	public static List<Marker> markers(Minecraft minecraft) {
		WaypointBook book = book(minecraft);
		int dimension = minecraft.world == null ? 0 : minecraft.world.dimension.getId();
		// Books never change and the server's list counts its changes, so this rebuilds only when needed.
		if (book != shownBook || dimension != shownDimension || SERVER.version() != shownServerVersion) {
			shownBook = book;
			shownDimension = dimension;
			shownServerVersion = SERVER.version();
			Stream<Marker> own = book.waypoints().stream()
				.filter(waypoint -> waypoint.visible() && waypoint.dimension() == dimension)
				.map(waypoint -> Marker.aboveBlock(waypoint.name(), waypoint.x(), waypoint.y(), waypoint.z(), waypoint.rgb()));
			markers = Stream.concat(own, SERVER.visibleHere().stream()).toList();
		}
		return markers;
	}

	private static Optional<String> contextOfCurrentWorld(Minecraft minecraft) {
		if (minecraft.isSingleplayer()) {
			return WaypointContext.of(true, minecraft.getServer().getWorldSaveName(), null);
		}
		ServerListEntry entry = minecraft.getCurrentServerEntry();
		if (entry != null) {
			return WaypointContext.of(false, null, entry.ip);
		}
		// Joined from the command line: there is no list entry, only the connection.
		if (minecraft.getNetworkHandler() != null
				&& minecraft.getNetworkHandler().getConnection().getAddress() instanceof InetSocketAddress address) {
			return WaypointContext.of(false, null, address.getHostString() + ":" + address.getPort());
		}
		return Optional.empty();
	}

	private static int floor(double value) {
		return (int) Math.floor(value);
	}
}
