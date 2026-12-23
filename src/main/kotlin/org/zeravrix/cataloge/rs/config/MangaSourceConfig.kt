package org.zeravrix.cataloge.rs.config

public interface MangaSourceConfig {

	public operator fun <T> get(key: ConfigKey<T>): T
}
