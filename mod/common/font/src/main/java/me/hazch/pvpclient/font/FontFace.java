package me.hazch.pvpclient.font;

import java.io.IOException;
import java.io.InputStream;

import me.hazch.pvpclient.font.download.RemoteFont;

/**
 * The fonts offered: the ones the client ships (Geist, from the screens), ones downloaded when first chosen, the one
 * picked in the catalog of downloadable fonts, or a file of the player's. Stored by constant name.
 */
public enum FontFace {
	GEIST("Geist", "Geist-Regular.ttf"),
	GEIST_BOLD("Gruesa", "Geist-SemiBold.ttf"),
	MONO("Mono", "GeistMono-Medium.ttf"),
	INTER("Inter", "inter", "5.3.1", "7c7c718a62e315a83fb5b5b0b086028bae10fc153701cf0f0b168e5f5a0c28f9"),
	ROBOTO("Roboto", "roboto", "5.3.1", "9ee3f5a5051700f9bc671d383ce46ee9f238543c4ce0c2dc3d6c23b55cf0efe4"),
	RUBIK("Rubik", "rubik", "5.3.1", "44e37413a60a4319d2798706ab24ba52172a29ab4b1ae3c02e7cf053bf03f286"),
	UBUNTU("Ubuntu", "ubuntu", "5.3.1", "49cf618b333817b2f9b6e0dc37039aa9a7a263b58e30c8e827798ae56a1152a7"),
	OUTFIT("Outfit", "outfit", "5.3.1", "5a3544ab64f4141df71b00c1b419a8db7875b3fdbecac0ac6719ee6b22492b63"),
	FIRA_SANS("Fira Sans", "fira-sans", "5.3.1", "c60f781befa4637d90f51bdbc05bdf61a1326b5d8f391e02225261c0b1ece359"),
	SOURCE_SANS("Source Sans", "source-sans-3", "5.3.2",
		"a79607c58a37e2db32ad1df45acaec8462b112293b90ce282a2942292f887fef"),
	JETBRAINS_MONO("JetBrains", "jetbrains-mono", "5.3.1",
		"473c93ad62d89abd8431c8f5d744c83fe2e3f87d05b2f80c06355f240058d813"),
	CATALOG("Catálogo", null, null),
	FILE("Archivo propio", null, null);

	/** Where the screens' fonts are in the client's jar, with their licence. */
	private static final String BUNDLED_FOLDER = "/assets/pvpclient-gui/font/";

	private final String label;
	private final String bundled;
	private final RemoteFont remote;

	FontFace(String label, String bundled) {
		this(label, bundled, null);
	}

	FontFace(String label, String id, String version, String sha256) {
		this(label, null, new RemoteFont(id, version, sha256));
	}

	FontFace(String label, String bundled, RemoteFont remote) {
		this.label = label;
		this.bundled = bundled;
		this.remote = remote;
	}

	public String label() {
		return label;
	}

	/** The file name of the shipped font; null unless the client ships it. */
	public String bundled() {
		return bundled;
	}

	/** Null unless it is downloaded. */
	public RemoteFont remote() {
		return remote;
	}

	/**
	 * The shipped font's file, from the client's jar.
	 *
	 * @throws IOException when this face is not shipped or the jar lacks the file
	 */
	public InputStream openBundled() throws IOException {
		InputStream in = bundled == null ? null : FontFace.class.getResourceAsStream(BUNDLED_FOLDER + bundled);
		if (in == null) {
			throw new IOException("No bundled font for " + name());
		}
		return in;
	}
}
