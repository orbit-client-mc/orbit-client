package me.hazch.pvpclient.cosmetics.list;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class BadgeListParserTest {

	private static final String ALICE = "11111111-1111-4111-8111-111111111111";
	private static final String BOB = "22222222-2222-4222-9222-222222222222";

	@Test
	void readsTheEntriesAndTheSequence() {
		BadgeList list = parse("{\"format\":1,\"sequence\":42,\"entries\":["
			+ entry(ALICE, "donor") + "," + entry(BOB, "contributor") + "]}");

		assertThat(list.sequence()).isEqualTo(42);
		assertThat(list.entries()).containsEntry(UUID.fromString(ALICE), BadgeKind.DONOR)
			.containsEntry(UUID.fromString(BOB), BadgeKind.CONTRIBUTOR);
	}

	@Test
	void unknownFieldsAreIgnored() {
		BadgeList list = parse("{\"later\":{\"a\":[1,2]},\"format\":1,\"sequence\":1,\"entries\":["
			+ "{\"note\":[true],\"uuid\":\"" + ALICE + "\",\"kind\":\"donor\"}]}");

		assertThat(list.entries()).hasSize(1);
	}

	@Test
	void anUnknownKindSkipsOnlyThatEntry() {
		BadgeList list = parse(list(entry(ALICE, "legend") + "," + entry(BOB, "donor")));

		assertThat(list.entries()).containsOnlyKeys(UUID.fromString(BOB));
	}

	@Test
	void uuidsThatAreNotPremiumOrNotWellFormedAreSkipped() {
		String offline = "33333333-3333-3333-8333-333333333333";
		BadgeList list = parse(list(entry(offline, "donor") + "," + entry("1-1-4-8-1", "donor") + ","
			+ entry("not a uuid", "donor") + ",{\"kind\":\"donor\"}," + entry(BOB, "donor")));

		assertThat(list.entries()).containsOnlyKeys(UUID.fromString(BOB));
	}

	@Test
	void aRepeatedPlayerRejectsTheList() {
		assertRejected(list(entry(ALICE, "donor") + "," + entry(ALICE, "contributor")));
	}

	@Test
	void aNewerFormatIsRejected() {
		assertRejected("{\"format\":2,\"sequence\":1,\"entries\":[]}");
	}

	@Test
	void aListMissingFormatSequenceOrEntriesIsRejected() {
		assertRejected("{\"sequence\":1,\"entries\":[]}");
		assertRejected("{\"format\":1,\"entries\":[]}");
		assertRejected("{\"format\":1,\"sequence\":1}");
	}

	@Test
	void aNegativeOrFractionalSequenceIsRejected() {
		assertRejected("{\"format\":1,\"sequence\":-1,\"entries\":[]}");
		assertRejected("{\"format\":1,\"sequence\":1.5,\"entries\":[]}");
	}

	@Test
	void lenientOrTrailingJsonIsRejected() {
		assertRejected("{format:1,sequence:1,entries:[]}");
		assertRejected("{\"format\":1,\"sequence\":1,\"entries\":[]} {}");
		assertRejected("[]");
		assertRejected("");
		assertRejected("{\"format\":1,\"sequence\":1,\"entries\":[");
	}

	@Test
	void deeplyNestedUnknownDataDoesNotOverflow() {
		String deep = "[".repeat(100_000) + "]".repeat(100_000);

		BadgeList list = parse("{\"x\":" + deep + ",\"format\":1,\"sequence\":1,\"entries\":[]}");

		assertThat(list.entries()).isEmpty();
	}

	@Test
	void moreEntriesThanTheLimitRejectTheList() {
		StringBuilder entries = new StringBuilder();
		for (int i = 0; i <= BadgeListParser.MAX_ENTRIES; i++) {
			entries.append(i == 0 ? "" : ",").append("{}");
		}

		assertRejected(list(entries.toString()));
	}

	private static String entry(String uuid, String kind) {
		return "{\"uuid\":\"" + uuid + "\",\"kind\":\"" + kind + "\"}";
	}

	private static String list(String entries) {
		return "{\"format\":1,\"sequence\":1,\"entries\":[" + entries + "]}";
	}

	private static BadgeList parse(String json) {
		return BadgeListParser.parse(json.getBytes(StandardCharsets.UTF_8));
	}

	private static void assertRejected(String json) {
		assertThatThrownBy(() -> parse(json)).isInstanceOf(RejectedListException.class);
	}
}
