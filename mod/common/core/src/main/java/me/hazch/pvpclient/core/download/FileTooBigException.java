package me.hazch.pvpclient.core.download;

import java.io.IOException;

/** A download went over its size limit. */
public final class FileTooBigException extends IOException {

	public FileTooBigException(int maxBytes) {
		super("A file is over the limit of " + maxBytes + " bytes");
	}
}
