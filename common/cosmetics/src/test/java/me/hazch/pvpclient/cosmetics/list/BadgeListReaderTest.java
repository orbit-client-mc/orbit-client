package me.hazch.pvpclient.cosmetics.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.Test;

class BadgeListReaderTest {

	private static final byte[] LIST = "{\"format\":1,\"sequence\":5,\"entries\":[]}".getBytes(StandardCharsets.UTF_8);

	private final KeyPair first = TestKeys.newKey();
	private final KeyPair second = TestKeys.newKey();
	private final BadgeListReader reader = TestKeys.readerTrusting("k1", first);

	@Test
	void acceptsAListSignedByATrustedKey() {
		assertThat(reader.read(LIST, signatures("k1", first), 0).sequence()).isEqualTo(5);
	}

	@Test
	void rejectsAListChangedAfterSigning() {
		byte[] changed = LIST.clone();
		changed[changed.length - 2] = ' ';

		assertRejected(changed, signatures("k1", first), 0);
	}

	@Test
	void rejectsAKeyThatIsNotTrustedEvenUnderATrustedName() {
		assertRejected(LIST, signatures("k1", second), 0);
		assertRejected(LIST, signatures("k9", first), 0);
	}

	@Test
	void oneTrustedSignatureAmongSeveralIsEnough() {
		String both = "[" + TestKeys.signature("k9", second, LIST) + "," + TestKeys.signature("k1", first, LIST) + "]";

		assertThat(reader.read(LIST, bytes(both), 0).sequence()).isEqualTo(5);
	}

	@Test
	void aRotatedKeyNoLongerVerifies() {
		BadgeListReader next = TestKeys.readerTrusting("k2", second);

		assertThatThrownBy(() -> next.read(LIST, signatures("k1", first), 0)).isInstanceOf(RejectedListException.class);
	}

	@Test
	void rejectsAnOlderListThanTheOneAlreadyHeld() {
		assertRejected(LIST, signatures("k1", first), 6);
	}

	@Test
	void acceptsTheSameSequenceAgain() {
		assertThat(reader.read(LIST, signatures("k1", first), 5).sequence()).isEqualTo(5);
	}

	@Test
	void rejectsBrokenOrOversizedSignatureFiles() {
		assertRejected(LIST, bytes("not json"), 0);
		assertRejected(LIST, bytes("[{\"key\":\"k1\",\"sig\":\"%%%\"}]"), 0);
		assertRejected(LIST, bytes("[{\"key\":\"k1\",\"sig\":\"AAAA\"}]"), 0);
		assertRejected(LIST, bytes("[]"), 0);
		// Gson 2.10 reports a broken escape with an exception of its own kind.
		assertRejected(LIST, bytes("[{\"key\":\"" + '\\' + "uZZZZ\"}]"), 0);
		assertRejected(LIST, new byte[BadgeListReader.MAX_SIGNATURE_BYTES + 1], 0);
	}

	@Test
	void rejectsAnOversizedListBeforeLookingAtIt() {
		byte[] huge = new byte[BadgeListReader.MAX_LIST_BYTES + 1];
		Arrays.fill(huge, (byte) ' ');

		assertRejected(huge, signatures("k1", first), 0);
	}

	@Test
	void withoutTrustedKeysNothingIsAccepted() {
		BadgeListReader nobody = new BadgeListReader(TrustedKeys.of(Map.of()));

		assertThatThrownBy(() -> nobody.read(LIST, signatures("k1", first), 0)).isInstanceOf(RejectedListException.class);
	}

	@Test
	void aMalformedTrustedKeyFailsAtOnce() {
		assertThatThrownBy(() -> TrustedKeys.of(Map.of("k1", "AAAA"))).isInstanceOf(IllegalArgumentException.class);
	}

	private void assertRejected(byte[] list, byte[] signature, long minSequence) {
		assertThatThrownBy(() -> reader.read(list, signature, minSequence)).isInstanceOf(RejectedListException.class);
	}

	private static byte[] signatures(String name, KeyPair key) {
		return TestKeys.signatures(name, key, LIST);
	}

	private static byte[] bytes(String text) {
		return text.getBytes(StandardCharsets.UTF_8);
	}
}
