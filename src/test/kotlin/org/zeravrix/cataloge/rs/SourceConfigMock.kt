package org.zeravrix.cataloge.rs

import org.zeravrix.cataloge.rs.config.ConfigKey
import org.zeravrix.cataloge.rs.config.MangaSourceConfig

internal class SourceConfigMock : MangaSourceConfig {

	override fun <T> get(key: ConfigKey<T>): T = key.defaultValue
}