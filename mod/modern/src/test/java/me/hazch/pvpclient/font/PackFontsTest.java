package me.hazch.pvpclient.font;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.repository.BuiltInPackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.junit.jupiter.api.Test;

class PackFontsTest {

	private static final Identifier DEFAULT = Identifier.withDefaultNamespace("font/default.json");
	private static final Identifier LETTERS = Identifier.withDefaultNamespace("font/include/default.json");
	private static final Identifier LATIN_PAGE = Identifier.withDefaultNamespace("textures/font/ascii.png");

	/** A pack that only answers for its id, which is all the check reads. */
	private static Resource from(String packId) {
		PackResources pack = (PackResources) Proxy.newProxyInstance(PackResources.class.getClassLoader(),
			new Class<?>[] {PackResources.class}, (proxy, method, args) -> "packId".equals(method.getName()) ? packId : null);
		return new Resource(pack, () -> new ByteArrayInputStream(new byte[0]));
	}

	private static ResourceManager resources(Map<Identifier, List<Resource>> stacks) {
		return new ResourceManager() {
			@Override
			public Optional<Resource> getResource(Identifier location) {
				List<Resource> stack = stacks.getOrDefault(location, List.of());
				return stack.isEmpty() ? Optional.empty() : Optional.of(stack.getLast());
			}

			@Override
			public Set<String> getNamespaces() {
				return Set.of();
			}

			@Override
			public List<Resource> getResourceStack(Identifier location) {
				return stacks.getOrDefault(location, List.of());
			}

			@Override
			public Map<Identifier, Resource> listResources(String directory, Selector selector) {
				return Map.of();
			}

			@Override
			public Map<Identifier, List<Resource>> listResourceStacks(String directory, Selector selector) {
				return Map.of();
			}

			@Override
			public Stream<PackResources> listPacks() {
				return Stream.of();
			}
		};
	}

	private static Resource vanilla() {
		return from(BuiltInPackSource.VANILLA_ID);
	}

	@Test
	void theGamesOwnFontIsNoPacksFont() {
		ResourceManager game = resources(Map.of(DEFAULT, List.of(vanilla()), LETTERS, List.of(vanilla()),
			LATIN_PAGE, List.of(vanilla())));

		assertThat(PackFonts.bringsFont(game)).isFalse();
	}

	@Test
	void aPackWithItsOwnLettersBringsAFont() {
		ResourceManager newPage = resources(Map.of(LETTERS, List.of(vanilla()),
			LATIN_PAGE, List.of(vanilla(), from("file/pack"))));
		ResourceManager newLetters = resources(Map.of(LETTERS, List.of(vanilla(), from("server")),
			LATIN_PAGE, List.of(vanilla())));

		assertThat(PackFonts.bringsFont(newPage)).isTrue();
		assertThat(PackFonts.bringsFont(newLetters)).isTrue();
	}

	@Test
	void aPackThatOnlyAddsIconsBringsNoFont() {
		ResourceManager icons = resources(Map.of(DEFAULT, List.of(vanilla(), from("server")), LETTERS, List.of(vanilla()),
			LATIN_PAGE, List.of(vanilla())));

		assertThat(PackFonts.bringsFont(icons)).isFalse();
	}
}
