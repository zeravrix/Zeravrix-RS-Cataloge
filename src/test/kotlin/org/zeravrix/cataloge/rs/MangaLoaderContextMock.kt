package org.zeravrix.cataloge.rs

import com.koushikdutta.quack.QuackContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.zeravrix.cataloge.rs.bitmap.Bitmap
import org.zeravrix.cataloge.rs.config.MangaSourceConfig
import org.zeravrix.cataloge.rs.model.MangaSource
import org.zeravrix.cataloge.rs.network.UserAgents
import org.zeravrix.cataloge.rs.util.await
import org.zeravrix.cataloge.rs.util.requireBody
import org.zeravrix.cataloge.rs.test_util.BitmapTestImpl
import java.awt.image.BufferedImage
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO

internal object MangaLoaderContextMock : MangaLoaderContext() {

	override val cookieJar = InMemoryCookieJar()

	override val httpClient: OkHttpClient = OkHttpClient.Builder()
		.cookieJar(cookieJar)
		.addInterceptor(CommonHeadersInterceptor())
		.addInterceptor(CloudFlareInterceptor())
		.connectTimeout(20, TimeUnit.SECONDS)
		.readTimeout(60, TimeUnit.SECONDS)
		.writeTimeout(20, TimeUnit.SECONDS)
		.build()

	init {
		loadTestCookies()
	}

	@Deprecated("Provide a base url")
	override suspend fun evaluateJs(script: String): String? = evaluateJs("", script)

	override suspend fun evaluateJs(baseUrl: String, script: String): String? {
		return QuackContext.create().use {
			it.evaluate(script)?.toString()
		}
	}

	override fun getConfig(source: MangaSource): MangaSourceConfig {
		return SourceConfigMock()
	}

	override fun getDefaultUserAgent(): String = UserAgents.FIREFOX_MOBILE

	override fun redrawImageResponse(response: Response, redraw: (Bitmap) -> Bitmap): Response {
		val srcImage = response.requireBody().byteStream().use(ImageIO::read)
		checkNotNull(srcImage) { "Cannot decode image" }
		val resImage = (redraw(BitmapTestImpl(srcImage)) as BitmapTestImpl)
		return response.newBuilder()
			.body(resImage.compress("png").toResponseBody("image/png".toMediaTypeOrNull()))
			.build()
	}

	override fun createBitmap(width: Int, height: Int): Bitmap {
		return BitmapTestImpl(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB))
	}

	suspend fun doRequest(url: String, source: MangaSource?): Response {
		val request = Request.Builder()
			.get()
			.url(url)
		if (source != null) {
			request.tag(MangaSource::class.java, source)
		}
		return httpClient.newCall(request.build()).await()
	}

	private fun loadTestCookies() {
		// https://addons.mozilla.org/ru/firefox/addon/cookies-txt/
		javaClass.getResourceAsStream("/cookies.txt")?.use {
			cookieJar.loadFromStream(it)
		} ?: println("No cookies loaded!")
	}
}
