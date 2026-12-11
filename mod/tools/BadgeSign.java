package me.hazch.pvpclient.tools;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Keeps the badge members and publishes the signed list the client downloads. Run from the repository root:
 *
 * <pre>
 * java mod/tools/BadgeSign.java keygen &lt;private key file, outside the repository&gt;
 * java mod/tools/BadgeSign.java add &lt;members file&gt; &lt;uuid&gt; &lt;donor|contributor&gt;
 * java mod/tools/BadgeSign.java remove &lt;members file&gt; &lt;uuid&gt; [donor|contributor]
 * java mod/tools/BadgeSign.java sign &lt;members file&gt; &lt;private key file&gt; &lt;key name&gt; &lt;output folder&gt;
 * </pre>
 *
 * The private key is what makes a list genuine: never commit it, and keep a copy somewhere safe.
 */
public final class BadgeSign {

	private static final int RAW_KEY_BYTES = 32;
	private static final int PREMIUM_UUID_VERSION = '4';
	private static final int VERSION_INDEX = 14;
	/** When one player has several kinds, the first of these they have is the one published. */
	private static final List<String> KINDS_BY_PRIORITY = List.of("contributor", "donor");
	private static final Pattern UUID_TEXT =
		Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
	private static final Pattern KEY_NAME = Pattern.compile("[A-Za-z0-9]{1,32}");
	private static final Pattern SEQUENCE = Pattern.compile("\"sequence\":(\\d{1,18})");

	private BadgeSign() {
	}

	public static void main(String[] args) throws Exception {
		String command = args.length == 0 ? "" : args[0];
		if (command.equals("keygen") && args.length == 2) {
			String publicKey = keygen(Path.of(args[1]), Path.of(""));
			System.out.println("Private key written to " + args[1] + ". Keep it out of the repository and back it up.");
			System.out.println("Public key (goes in the client): " + publicKey);
		} else if (command.equals("add") && args.length == 4) {
			add(Path.of(args[1]), args[2], args[3]);
		} else if (command.equals("remove") && (args.length == 3 || args.length == 4)) {
			remove(Path.of(args[1]), args[2], args.length == 4 ? args[3] : null);
		} else if (command.equals("sign") && args.length == 5) {
			int players = sign(Path.of(args[1]), Path.of(args[2]), args[3], Path.of(args[4]));
			System.out.println("Wrote list.json and list.json.sig to " + args[4] + ": " + players + " player(s)");
		} else {
			System.err.println("Usage: keygen <key> | add <members> <uuid> <kind> | remove <members> <uuid> [kind]"
				+ " | sign <members> <key> <key name> <out folder>");
			System.exit(2);
		}
	}

	/** Writes a new private key and returns the public one, as the base64 of its raw bytes. */
	public static String keygen(Path privateKey, Path repository) throws IOException, GeneralSecurityException {
		if (privateKey.toAbsolutePath().normalize().startsWith(repository.toAbsolutePath().normalize())) {
			throw new IllegalArgumentException("The private key must not be inside the repository: " + privateKey);
		}
		if (isInGitWorkTree(privateKey)) {
			throw new IllegalArgumentException("The private key must not be inside a git repository: " + privateKey);
		}
		KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
		Files.createDirectories(privateKey.toAbsolutePath().getParent());
		// CREATE_NEW: losing an existing key would orphan every client that trusts it.
		Files.writeString(privateKey, Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()),
			StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
		byte[] encoded = pair.getPublic().getEncoded();
		return Base64.getEncoder().encodeToString(
			Arrays.copyOfRange(encoded, encoded.length - RAW_KEY_BYTES, encoded.length));
	}

	/** Looks from the nearest folder that exists, with links resolved, so neither a link nor "." hides one. */
	private static boolean isInGitWorkTree(Path file) throws IOException {
		Path folder = file.toAbsolutePath().normalize().getParent();
		while (folder != null && !Files.exists(folder)) {
			folder = folder.getParent();
		}
		for (Path at = folder == null ? null : folder.toRealPath(); at != null; at = at.getParent()) {
			if (Files.exists(at.resolve(".git"))) {
				return true;
			}
		}
		return false;
	}

	public static void add(Path members, String uuid, String kind) throws IOException {
		Map<String, Set<String>> all = readMembers(members);
		all.computeIfAbsent(validUuid(uuid), ignored -> new TreeSet<>()).add(validKind(kind));
		writeMembers(members, all);
	}

	/** Removes one kind from a player, or the player altogether when {@code kind} is null. */
	public static void remove(Path members, String uuid, String kind) throws IOException {
		Map<String, Set<String>> all = readMembers(members);
		String player = validUuid(uuid);
		Set<String> kinds = all.get(player);
		if (kinds == null) {
			throw new IllegalArgumentException("That player is not on the list");
		}
		if (kind != null) {
			kinds.remove(validKind(kind));
		}
		if (kind == null || kinds.isEmpty()) {
			all.remove(player);
		}
		writeMembers(members, all);
	}

	/** @return how many players the signed list holds */
	public static int sign(Path members, Path privateKey, String keyName, Path outputFolder)
			throws IOException, GeneralSecurityException {
		if (!KEY_NAME.matcher(keyName).matches()) {
			throw new IllegalArgumentException("A key name is 1-32 letters or digits");
		}
		if (!Files.isRegularFile(members)) {
			throw new IllegalArgumentException("There is no members file at " + members);
		}
		Map<String, Set<String>> all = readMembers(members);
		if (all.isEmpty()) {
			throw new IllegalArgumentException("Nobody is on the list: publishing it would remove every badge");
		}
		Path listFile = outputFolder.resolve("list.json");
		String entries = all.entrySet().stream()
			.map(member -> "{\"uuid\":\"" + member.getKey() + "\",\"kind\":\"" + published(member.getValue()) + "\"}")
			.collect(Collectors.joining(",\n", "[\n", "\n]"));
		// The clock keeps the sequence rising even if the last published list is not at hand.
		long sequence = Math.max(previousSequence(listFile) + 1, Instant.now().getEpochSecond());
		byte[] list = ("{\"format\":1,\"sequence\":" + sequence + ",\"entries\":" + entries + "}\n")
			.getBytes(StandardCharsets.UTF_8);

		byte[] encodedKey = Base64.getDecoder().decode(Files.readString(privateKey).trim());
		PrivateKey key = KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(encodedKey));
		Signature signer = Signature.getInstance("Ed25519");
		signer.initSign(key);
		signer.update(list);
		String signature = "[{\"key\":\"" + keyName + "\",\"sig\":\""
			+ Base64.getEncoder().encodeToString(signer.sign()) + "\"}]\n";

		Files.createDirectories(outputFolder);
		Files.write(listFile, list);
		Files.writeString(outputFolder.resolve("list.json.sig"), signature);
		return all.size();
	}

	private static String published(Set<String> kinds) {
		return KINDS_BY_PRIORITY.stream().filter(kinds::contains).findFirst().orElseThrow();
	}

	private static long previousSequence(Path listFile) throws IOException {
		if (!Files.exists(listFile)) {
			return 0;
		}
		Matcher matcher = SEQUENCE.matcher(Files.readString(listFile));
		return matcher.find() ? Long.parseLong(matcher.group(1)) : 0;
	}

	private static String validUuid(String uuid) {
		String lower = uuid.trim().toLowerCase(Locale.ROOT);
		if (!UUID_TEXT.matcher(lower).matches() || lower.charAt(VERSION_INDEX) != PREMIUM_UUID_VERSION) {
			throw new IllegalArgumentException("Expected a premium account UUID (version 4, with dashes): " + uuid);
		}
		return lower;
	}

	private static String validKind(String kind) {
		if (!KINDS_BY_PRIORITY.contains(kind)) {
			throw new IllegalArgumentException("The kind is donor or contributor, not " + kind);
		}
		return kind;
	}

	/** One {@code <uuid> <kind>} pair per line; blank lines and lines starting with # are ignored. */
	private static Map<String, Set<String>> readMembers(Path members) throws IOException {
		Map<String, Set<String>> all = new TreeMap<>();
		if (!Files.exists(members)) {
			return all;
		}
		for (String line : Files.readAllLines(members)) {
			if (line.isBlank() || line.startsWith("#")) {
				continue;
			}
			String[] parts = line.trim().split("\\s+");
			if (parts.length != 2) {
				throw new IllegalArgumentException("Each line of " + members + " is: <uuid> <kind>");
			}
			all.computeIfAbsent(validUuid(parts[0]), ignored -> new TreeSet<>()).add(validKind(parts[1]));
		}
		return all;
	}

	private static void writeMembers(Path members, Map<String, Set<String>> all) throws IOException {
		List<String> lines = new ArrayList<>();
		all.forEach((uuid, kinds) -> kinds.forEach(kind -> lines.add(uuid + " " + kind)));
		Files.createDirectories(members.toAbsolutePath().getParent());
		Files.write(members, lines);
	}
}
