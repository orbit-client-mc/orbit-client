package me.hazch.pvpclient.cosmetics.cape.link;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The images a page names as its own ({@code og:image}), which is how a GIF site's page says where its GIF is. Not a
 * full HTML reader: it looks only at {@code meta} tags, with patterns that cannot backtrack for long whatever the
 * page holds.
 */
final class OgImages {

	/** Longer than any real tag; keeps a page without a closing bracket from being scanned again and again. */
	private static final int MAX_TAG = 2400;
	private static final Pattern META = Pattern.compile("<meta\\s([^<>]{1," + MAX_TAG + "}+)>",
		Pattern.CASE_INSENSITIVE);
	private static final Pattern ATTRIBUTE = Pattern.compile(
		"(?<![^\\s])(property|content)\\s{0,8}+=\\s{0,8}+(?:\"([^\"]*+)\"|'([^']*+)')", Pattern.CASE_INSENSITIVE);

	private OgImages() {
	}

	static List<String> in(String html) {
		List<String> images = new ArrayList<>();
		Matcher tags = META.matcher(html);
		while (tags.find()) {
			String property = null;
			String content = null;
			Matcher attributes = ATTRIBUTE.matcher(tags.group(1));
			while (attributes.find()) {
				String value = attributes.group(2) != null ? attributes.group(2) : attributes.group(3);
				if (attributes.group(1).equalsIgnoreCase("property")) {
					property = value;
				} else {
					content = value;
				}
			}
			if ("og:image".equalsIgnoreCase(property) && content != null && !content.isEmpty()) {
				images.add(content.replace("&amp;", "&"));
			}
		}
		return images;
	}
}
