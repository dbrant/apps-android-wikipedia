package org.wikipedia.gallery

import kotlinx.serialization.Serializable

@Serializable
class MediaList(private val items: List<MediaListItem>? = null) {

    private val revision: String? = null
    private val tid: String? = null

    fun getItems(vararg types: String): MutableList<MediaListItem> {
        val list = mutableListOf<MediaListItem>()
        items?.let { mediaList ->
            list.addAll(mediaList.filter { it.showInGallery && types.contains(it.type) })
        }
        return list
    }
}
