package org.zeravrix.cataloge.rs.exception

import okio.IOException
import org.zeravrix.cataloge.rs.InternalParsersApi
import org.zeravrix.cataloge.rs.model.MangaSource

/**
 * Authorization is required for access to the requested content
 */
public class AuthRequiredException @InternalParsersApi @JvmOverloads constructor(
	public val source: MangaSource,
	cause: Throwable? = null,
) : IOException("Authorization required", cause)
