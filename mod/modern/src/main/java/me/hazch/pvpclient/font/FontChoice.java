package me.hazch.pvpclient.font;

import me.hazch.pvpclient.font.download.RemoteFont;

/**
 * The font to give the game, read and checked on the client thread so that a font reload, which runs elsewhere, only
 * has to hand it over. Never changed once made.
 *
 * @param data          the whole TrueType file; not to be written to
 * @param sizePercent   the capitals' height (see {@link FontSize})
 * @param overridesPack whether it goes over a resource pack that brings its own font
 * @param remote        where it was downloaded from, to mark it when it turns out unusable; null for a local file
 * @param name          what to call it in the log
 */
record FontChoice(byte[] data, int sizePercent, boolean overridesPack, RemoteFont remote, String name) {
}
