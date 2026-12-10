package me.hazch.pvpclient.nametags;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.FormattedCharSink;

/**
 * The visual order text of a name tag that remembers the component it came from. The game submits name tags
 * as a sequence and builds a new one on every frame, so this is how the cache finds the entry by content when
 * the text is prepared later.
 *
 * @param source the name as the entity gave it
 * @param visual what {@code source.getVisualOrderText()} returned
 */
record NameTagSequence(Component source, FormattedCharSequence visual) implements FormattedCharSequence {
	@Override
	public boolean accept(FormattedCharSink sink) {
		return visual.accept(sink);
	}
}
