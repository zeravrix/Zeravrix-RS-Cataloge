@file:JvmName("MangaParsersUtils")

package org.zeravrix.cataloge.rs.util

import org.zeravrix.cataloge.rs.model.MangaChapter
import org.zeravrix.cataloge.rs.model.MangaListFilter
import kotlin.contracts.contract

public fun MangaListFilter?.isNullOrEmpty(): Boolean {
	contract {
		returns(false) implies (this@isNullOrEmpty != null)
	}
	return this == null || this.isEmpty()
}

public fun Collection<MangaChapter>.findById(chapterId: Long): MangaChapter? = find { x ->
	x.id == chapterId
}
