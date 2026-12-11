package me.hazch.pvpclient.cosmetics.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import me.hazch.pvpclient.tools.BadgeSign;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Round trip: what the signing tool writes is what the client accepts. */
class BadgeSignToolTest {

	private static final String ALICE = "11111111-1111-4111-8111-111111111111";

	@TempDir
	Path dir;

	@Test
	void aListWrittenByTheToolIsReadByTheClient() throws Exception {
		Path key = dir.resolve("secret.key");
		Path members = dir.resolve("members.txt");
		String publicKey = BadgeSign.keygen(key, dir.resolve("repo"));
		BadgeSign.add(members, ALICE, "donor");

		BadgeSign.sign(members, key, "k1", dir.resolve("out"));

		assertThat(read(publicKey).entries()).containsExactly(Map.entry(UUID.fromString(ALICE), BadgeKind.DONOR));
	}

	@Test
	void aPlayerWithBothKindsIsPublishedOnceAsContributorAndKeepsBothOnRecord() throws Exception {
		Path key = dir.resolve("secret.key");
		Path members = dir.resolve("members.txt");
		String publicKey = BadgeSign.keygen(key, dir.resolve("repo"));
		BadgeSign.add(members, ALICE, "donor");
		BadgeSign.add(members, ALICE, "contributor");

		BadgeSign.sign(members, key, "k1", dir.resolve("out"));
		assertThat(read(publicKey).entries()).containsEntry(UUID.fromString(ALICE), BadgeKind.CONTRIBUTOR);

		BadgeSign.remove(members, ALICE, "contributor");
		BadgeSign.sign(members, key, "k1", dir.resolve("out"));
		assertThat(read(publicKey).entries()).containsEntry(UUID.fromString(ALICE), BadgeKind.DONOR);
	}

	@Test
	void everySigningRaisesTheSequence() throws Exception {
		Path key = dir.resolve("secret.key");
		Path members = dir.resolve("members.txt");
		String publicKey = BadgeSign.keygen(key, dir.resolve("repo"));
		BadgeSign.add(members, ALICE, "donor");

		BadgeSign.sign(members, key, "k1", dir.resolve("out"));
		long first = read(publicKey).sequence();
		BadgeSign.sign(members, key, "k1", dir.resolve("out"));

		assertThat(read(publicKey).sequence()).isGreaterThan(first);
	}

	@Test
	void thePrivateKeyCannotBeWrittenInsideTheRepository() {
		Path repo = dir.resolve("repo");

		assertThatThrownBy(() -> BadgeSign.keygen(repo.resolve("sub").resolve("secret.key"), repo))
			.isInstanceOf(IllegalArgumentException.class);
		assertThat(repo.resolve("sub").resolve("secret.key")).doesNotExist();
	}

	@Test
	void thePrivateKeyCannotBeWrittenInsideAnyGitWorkTree() throws IOException {
		Path other = dir.resolve("other");
		Files.createDirectories(other.resolve(".git"));
		Path key = other.resolve("keys").resolve("secret.key");

		assertThatThrownBy(() -> BadgeSign.keygen(key, dir.resolve("repo")))
			.isInstanceOf(IllegalArgumentException.class);
		assertThat(key).doesNotExist();
	}

	@Test
	void signingWithAMistypedMembersFileWritesNothing() throws Exception {
		Path key = dir.resolve("secret.key");
		BadgeSign.keygen(key, dir.resolve("repo"));

		assertThatThrownBy(() -> BadgeSign.sign(dir.resolve("membres.txt"), key, "k1", dir.resolve("out")))
			.isInstanceOf(IllegalArgumentException.class);
		assertThat(dir.resolve("out").resolve("list.json")).doesNotExist();
	}

	@Test
	void aListWithNobodyOnItIsNotSigned() throws Exception {
		Path key = dir.resolve("secret.key");
		Path members = dir.resolve("members.txt");
		BadgeSign.keygen(key, dir.resolve("repo"));
		BadgeSign.add(members, ALICE, "donor");
		BadgeSign.remove(members, ALICE, null);

		assertThatThrownBy(() -> BadgeSign.sign(members, key, "k1", dir.resolve("out")))
			.isInstanceOf(IllegalArgumentException.class);
		assertThat(dir.resolve("out").resolve("list.json")).doesNotExist();
	}

	@Test
	void anExistingKeyIsNeverOverwritten() throws IOException {
		Path key = Files.writeString(dir.resolve("secret.key"), "keep me");

		assertThatThrownBy(() -> BadgeSign.keygen(key, dir.resolve("repo"))).isInstanceOf(Exception.class);
		assertThat(key).hasContent("keep me");
	}

	@Test
	void badUuidsAndKindsAreRefused() {
		Path members = dir.resolve("members.txt");

		assertThatThrownBy(() -> BadgeSign.add(members, "nope", "donor")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> BadgeSign.add(members, ALICE, "legend")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> BadgeSign.add(members, "33333333-3333-3333-8333-333333333333", "donor"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	private BadgeList read(String publicKey) throws IOException {
		return new BadgeListReader(TrustedKeys.of(Map.of("k1", publicKey))).read(
			Files.readAllBytes(dir.resolve("out").resolve("list.json")),
			Files.readAllBytes(dir.resolve("out").resolve("list.json.sig")), 0);
	}
}
