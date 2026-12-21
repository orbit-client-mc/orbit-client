package me.hazch.pvpclient.apollo;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * The fields of one protobuf message, read from the wire format: only as much of it as Apollo's messages need.
 * Nothing is read inside a field until it is asked for, so unknown fields cost nothing however deeply they nest,
 * and nothing here recurses. Anything broken throws {@link Malformed}, as does asking for a field as a kind it
 * was not sent as.
 */
final class ProtoFields {

	/** The bytes are not the message they should be. */
	static final class Malformed extends RuntimeException {
		Malformed(String why) {
			// Thrown by what a server sends: no stack trace to build.
			super(why, null, false, false);
		}
	}

	private static final int VARINT = 0;
	private static final int EIGHT_BYTES = 1;
	private static final int LENGTH = 2;
	private static final int FOUR_BYTES = 5;
	private static final int MAX_VARINT_BYTES = 10;
	private static final long MAX_FIELD_NUMBER = (1 << 29) - 1;
	private static final long UINT32_MAX = 0xFFFF_FFFFL;

	/** A field as it was sent: a varint keeps its value, a length-delimited one where its bytes are. */
	private record Field(int number, int type, long value, int from, int length) {
	}

	private final byte[] data;
	private final List<Field> fields;

	private ProtoFields(byte[] data, List<Field> fields) {
		this.data = data;
		this.fields = fields;
	}

	static ProtoFields read(byte[] data) {
		return read(data, 0, data.length);
	}

	private static ProtoFields read(byte[] data, int from, int length) {
		Cursor cursor = new Cursor(data, from, from + length);
		List<Field> fields = new ArrayList<>();
		while (cursor.hasMore()) {
			fields.add(cursor.field());
		}
		return new ProtoFields(data, fields);
	}

	boolean has(int number) {
		return last(number) != null;
	}

	/** Zero when it was left out, as protobuf leaves out a field at its default. */
	private long varint(int number) {
		Field field = last(number);
		return field == null ? 0 : expect(field, VARINT).value();
	}

	boolean bool(int number) {
		return varint(number) != 0;
	}

	/** An {@code int32}: a negative one is sent sign-extended to 64 bits. */
	int int32(int number) {
		return (int) varint(number);
	}

	/** A {@code sint32}: zigzag, so that small negative numbers stay short. */
	int sint32(int number) {
		long value = varint(number);
		if (value < 0 || value > UINT32_MAX) {
			throw new Malformed("Not a 32 bit number");
		}
		return (int) (value >>> 1) ^ -(int) (value & 1);
	}

	String text(int number) {
		Field field = last(number);
		return field == null ? "" : new String(data, expect(field, LENGTH).from(), field.length(), StandardCharsets.UTF_8);
	}

	/** The bytes of a length-delimited field; none when it was left out. */
	byte[] bytes(int number) {
		Field field = last(number);
		byte[] copy = new byte[field == null ? 0 : expect(field, LENGTH).length()];
		if (field != null) {
			System.arraycopy(data, field.from(), copy, 0, copy.length);
		}
		return copy;
	}

	/** A message inside this one; empty when it was left out. */
	ProtoFields message(int number) {
		Field field = last(number);
		return field == null ? new ProtoFields(data, List.of()) : nested(expect(field, LENGTH));
	}

	/**
	 * Every message of a repeated field. Each is only read when its turn comes, so the caller can leave a broken one
	 * out and keep the others.
	 */
	List<Repeated> repeated(int number) {
		return fields.stream()
			.filter(field -> field.number() == number)
			.<Repeated>map(field -> () -> nested(expect(field, LENGTH)))
			.toList();
	}

	@FunctionalInterface
	interface Repeated {
		ProtoFields read();
	}

	private ProtoFields nested(Field field) {
		return read(data, field.from(), field.length());
	}

	/** A field sent twice counts as its last value. */
	private Field last(int number) {
		for (int i = fields.size() - 1; i >= 0; i--) {
			if (fields.get(i).number() == number) {
				return fields.get(i);
			}
		}
		return null;
	}

	private static Field expect(Field field, int type) {
		if (field.type() != type) {
			throw new Malformed("Field " + field.number() + " is of another kind");
		}
		return field;
	}

	private static final class Cursor {

		private final byte[] data;
		private final int end;
		private int at;

		Cursor(byte[] data, int from, int end) {
			this.data = data;
			this.at = from;
			this.end = end;
		}

		boolean hasMore() {
			return at < end;
		}

		Field field() {
			long tag = varint();
			long number = tag >>> 3;
			int type = (int) (tag & 7);
			if (number < 1 || number > MAX_FIELD_NUMBER) {
				throw new Malformed("No such field number");
			}
			return switch (type) {
				case VARINT -> new Field((int) number, type, varint(), at, 0);
				case EIGHT_BYTES -> skipped((int) number, type, Long.BYTES);
				case FOUR_BYTES -> skipped((int) number, type, Integer.BYTES);
				case LENGTH -> skipped((int) number, type, varint());
				// Groups are long out of use, and Apollo has none.
				default -> throw new Malformed("A kind of field that is not read");
			};
		}

		private Field skipped(int number, int type, long length) {
			if (length < 0 || length > end - at) {
				throw new Malformed("A field longer than what is left");
			}
			Field field = new Field(number, type, 0, at, (int) length);
			at += (int) length;
			return field;
		}

		private long varint() {
			long value = 0;
			for (int i = 0; i < MAX_VARINT_BYTES && at < end; i++) {
				byte next = data[at++];
				value |= (long) (next & 0x7F) << (7 * i);
				if (next >= 0) {
					return value;
				}
			}
			throw new Malformed("A number that does not end");
		}
	}
}
