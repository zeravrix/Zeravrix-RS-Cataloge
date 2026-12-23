package org.zeravrix.cataloge.rs.exception

import okio.IOException
import org.json.JSONArray
import org.zeravrix.cataloge.rs.InternalParsersApi
import org.zeravrix.cataloge.rs.util.json.mapJSONNotNull

public class GraphQLException @InternalParsersApi constructor(errors: JSONArray) : IOException() {

	public val messages: List<String> = errors.mapJSONNotNull {
		it.getString("message")
	}

	override val message: String
		get() = messages.joinToString("\n")
}
