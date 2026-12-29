package com.panoli707.aetherio.nativeapp.data

import org.json.JSONObject

internal enum class ArtworkSelectionKind { PORTRAIT, BACKDROP, LOGO }

/** An empty logo uses title text unless the title overlay is explicitly hidden. */
internal data class ArtworkSelection(val url: String, val ratio: Float = 2f / 3f, val hideTitle: Boolean = false) {
    fun encode(): String = JSONObject().put("url", url).put("ratio", ratio).put("hideTitle", hideTitle).toString()
    companion object {
        fun decode(raw: String?): ArtworkSelection? = runCatching {
            val json = JSONObject(requireNotNull(raw))
            val url = json.getString("url")
            require(url.isEmpty() || CatalogJson.image(url) != null ||
                Regex("file:///android_asset/anime-logos/anilist_[0-9]+\\.png").matches(url))
            val ratio = json.getDouble("ratio").toFloat()
            require(ratio.isFinite() && ratio in .35f..3f)
            ArtworkSelection(url, ratio, url.isEmpty() && json.optBoolean("hideTitle"))
        }.getOrNull()
    }
}

internal object ArtworkSelectionIdentity {
    fun key(item: MediaItem, kind: ArtworkSelectionKind) = "${kind.name}:${CanonicalArtworkIdentity.key(item)}"
}

internal data class ArtworkOption(val url: String, val label: String)
