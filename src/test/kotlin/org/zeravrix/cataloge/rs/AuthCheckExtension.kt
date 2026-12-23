package org.zeravrix.cataloge.rs

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.extension.BeforeAllCallback
import org.junit.jupiter.api.extension.ExtensionContext
import org.zeravrix.cataloge.rs.model.MangaParserSource
import org.zeravrix.cataloge.rs.util.runCatchingCancellable

class AuthCheckExtension : BeforeAllCallback {

	private val loaderContext: MangaLoaderContext = MangaLoaderContextMock

	override fun beforeAll(context: ExtensionContext) {
		val source = MangaParserSource.valueOf(System.getProperty("source"))
		run {
			val parser = loaderContext.newParserInstance(source)
			parser.authorizationProvider?.let {
				checkAuthorization(source, it)
			}
		}
	}

	private fun checkAuthorization(source: MangaParserSource, parser: MangaParserAuthProvider) = runTest {
		runCatchingCancellable {
			parser.getUsername()
		}.onSuccess { _ ->
			println("Signed in to ${source.name}")
		}.onFailure { error ->
			System.err.println("Auth failed for ${source.name}: ${error.javaClass.name}")
		}
	}
}
