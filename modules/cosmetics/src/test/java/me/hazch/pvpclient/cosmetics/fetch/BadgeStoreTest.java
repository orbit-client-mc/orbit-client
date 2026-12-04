package me.hazch.pvpclient.cosmetics.fetch;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.Optional;
import java.util.UUID;

import me.hazch.pvpclient.cosmetics.list.BadgeKind;
import me.hazch.pvpclient.cosmetics.list.RejectedListException;
import me.hazch.pvpclient.cosmetics.list.TestKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BadgeStoreTest {

	private static final UUID ALICE = UUID.fromString("11111111-1111-4111-8111-111111111111");

	@TempDir
	Path dir;

	private final KeyPair key = TestKeys.newKey();

	@Test
	void startsWithNobody() {
		assertThat(store(key).kindOf(ALICE)).isNull();
	}

	@Test
	void anAcceptedListIsUsedAndSurvivesARestart() throws IOException {
		store(key).accept(signed(5, "donor", key));

		BadgeStore restarted = store(key);
		restarted.loadCache();

		assertThat(restarted.kindOf(ALICE)).isEqualTo(BadgeKind.DONOR);
	}

	@Test
	void aRejectedListKeepsWhatWasThere() throws IOException {
		BadgeStore store = store(key);
		store.accept(signed(5, "donor", key));

		assertThatThrownBy(() -> store.accept(signed(4, "contributor", key))).isInstanceOf(RejectedListException.class);
		assertThat(store.kindOf(ALICE)).isEqualTo(BadgeKind.DONOR);
	}

	@Test
	void anOlderListIsStillRejectedAfterARestart() throws IOException {
		store(key).accept(signed(5, "donor", key));
		BadgeStore restarted = store(key);
		restarted.loadCache();

		assertThatThrownBy(() -> restarted.accept(signed(4, "donor", key))).isInstanceOf(RejectedListException.class);
	}

	@Test
	void aCacheSignedByARetiredKeyIsIgnoredAlongWithItsSequence() throws IOException {
		store(key).accept(signed(1_000, "donor", key));
		KeyPair next = TestKeys.newKey();
		BadgeStore updated = store(next);

		updated.loadCache();
		assertThat(updated.kindOf(ALICE)).isNull();

		updated.accept(signed(5, "contributor", next));
		assertThat(updated.kindOf(ALICE)).isEqualTo(BadgeKind.CONTRIBUTOR);
	}

	@Test
	void aDamagedCacheIsIgnored() throws IOException {
		store(key).accept(signed(5, "donor", key));
		Files.writeString(dir.resolve(BadgeCache.LIST_FILE), "garbage");
		BadgeStore restarted = store(key);

		restarted.loadCache();

		assertThat(restarted.kindOf(ALICE)).isNull();
	}

	@Test
	void theCacheHoldsTheExactBytes() throws IOException {
		SignedList signed = signed(5, "donor", key);

		store(key).accept(signed);

		assertThat(dir.resolve(BadgeCache.LIST_FILE)).hasBinaryContent(signed.list());
		assertThat(dir.resolve(BadgeCache.SIGNATURE_FILE)).hasBinaryContent(signed.signature());
	}

	@Test
	void withoutACacheNothingIsWritten() throws IOException {
		BadgeStore store = new BadgeStore(TestKeys.readerTrusting("k1", key), Optional.empty());

		store.loadCache();
		store.accept(signed(5, "donor", key));

		assertThat(store.kindOf(ALICE)).isEqualTo(BadgeKind.DONOR);
		assertThat(dir).isEmptyDirectory();
	}

	private BadgeStore store(KeyPair trusted) {
		return new BadgeStore(TestKeys.readerTrusting("k1", trusted), Optional.of(new BadgeCache(dir)));
	}

	private static SignedList signed(long sequence, String kind, KeyPair signer) {
		byte[] list = ("{\"format\":1,\"sequence\":" + sequence + ",\"entries\":[{\"uuid\":\"" + ALICE
			+ "\",\"kind\":\"" + kind + "\"}]}").getBytes(StandardCharsets.UTF_8);
		return new SignedList(list, TestKeys.signatures("k1", signer, list));
	}
}
