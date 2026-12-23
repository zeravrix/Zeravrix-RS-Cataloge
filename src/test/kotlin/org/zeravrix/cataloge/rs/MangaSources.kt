package org.zeravrix.cataloge.rs

import org.junit.jupiter.api.extension.ExtensionContext
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.ArgumentsProvider
import org.junit.jupiter.params.provider.ArgumentsSource
import org.zeravrix.cataloge.rs.model.MangaParserSource
import java.util.stream.Stream

@ArgumentsSource(SelectedSource::class)
internal annotation class MangaSources

internal class SelectedSource : ArgumentsProvider {
    override fun provideArguments(context: ExtensionContext): Stream<out Arguments> =
        Stream.of(Arguments.of(MangaParserSource.valueOf(System.getProperty("source"))))
}
