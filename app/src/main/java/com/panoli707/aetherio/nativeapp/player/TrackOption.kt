package com.panoli707.aetherio.nativeapp.player

import androidx.media3.common.Tracks
import androidx.media3.common.C
import java.util.Locale

internal fun Tracks.Group.trackOption(index: Int, id: String, number: Int): PlayerTrackOption {
    val language = Locale.forLanguageTag(getTrackFormat(index).language.orEmpty().replace('_', '-'))
    val spanish = Locale.forLanguageTag("es")
    val label = language.getDisplayName(spanish).takeIf {
        language.language.isNotEmpty() && language.language != "und" &&
            !language.getDisplayLanguage(spanish).equals(language.language, ignoreCase = true)
    }?.replaceFirstChar { it.titlecase(spanish) } ?: if (type == C.TRACK_TYPE_TEXT) "Subtítulos $number" else "Pista $number"

    return PlayerTrackOption(
        id = id,
        label = label,
        selected = isTrackSelected(index),
        enabled = isTrackSupported(index, /* allowExceedsCapabilities = */ type == C.TRACK_TYPE_AUDIO)
    )
}

internal fun List<PlayerTrackOption>.withDistinctLabels(): List<PlayerTrackOption> {
    val counts = groupingBy(PlayerTrackOption::label).eachCount()
    return mapIndexed { index, option ->
        if (counts.getValue(option.label) > 1) option.copy(label = "${option.label} · Pista ${index + 1}") else option
    }
}
