package me.hazch.pvpclient.visual.shaderpack.preprocess;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import me.hazch.pvpclient.visual.shaderpack.MemoryPack;
import me.hazch.pvpclient.visual.shaderpack.source.PackException;
import me.hazch.pvpclient.visual.shaderpack.source.PackSource;
import org.junit.jupiter.api.Test;

class IncludeScannerBudgetTest {

	/** A pack that counts how many files were actually read. */
	private static final class CountingPack implements PackSource {
		private final MemoryPack inner;
		private final AtomicInteger reads = new AtomicInteger();

		private CountingPack(MemoryPack inner) {
			this.inner = inner;
		}

		@Override
		public String name() {
			return inner.name();
		}

		@Override
		public boolean exists(String path) {
			return inner.exists(path);
		}

		@Override
		public Optional<byte[]> readBytes(String path, long maxBytes) {
			reads.incrementAndGet();
			return inner.readBytes(path, maxBytes);
		}

		@Override
		public List<String> list(String directory) {
			return inner.list(directory);
		}

		@Override
		public void close() {
			inner.close();
		}
	}

	@Test
	void nothingIsReadOnceTheBudgetIsSpent() {
		String[] entries = new String[20];
		for (int i = 0; i < 10; i++) {
			entries[i * 2] = "shaders/f" + i + ".fsh";
			entries[i * 2 + 1] = "x".repeat(100);
		}
		CountingPack pack = new CountingPack(MemoryPack.of(entries));
		IncludeScanner scanner = new IncludeScanner(pack, 250);
		int refused = 0;
		for (int i = 0; i < 10; i++) {
			try {
				scanner.scan("shaders/f" + i + ".fsh", (path, text) -> { });
			} catch (PackException e) {
				refused++;
			}
		}
		// The third file takes the scan over its budget; the other seven are refused before they are read.
		assertThat(pack.reads.get()).isEqualTo(3);
		assertThat(refused).isEqualTo(8);
		assertThat(scanner.isExhausted()).isTrue();
	}

	@Test
	void aSmallPackIsNeverExhausted() {
		CountingPack pack = new CountingPack(MemoryPack.of("shaders/a.fsh", "void main() {}\n"));
		IncludeScanner scanner = new IncludeScanner(pack);
		scanner.scan("shaders/a.fsh", (path, text) -> { });
		assertThat(scanner.isExhausted()).isFalse();
	}
}
