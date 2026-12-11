package me.hazch.pvpclient.cosmetics.cape;

import java.nio.file.Path;

/** The file the cape is made from; a changed one is told apart by its size and time. */
public record CapeSource(Path file, long size, long modifiedMillis) {
}
