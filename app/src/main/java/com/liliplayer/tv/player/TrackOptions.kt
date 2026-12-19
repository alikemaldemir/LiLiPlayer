package com.liliplayer.tv.player

import com.liliplayer.tv.ui.i18n.I18n

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.Tracks

data class TrackOption(
    val type: Int,
    val label: String,
    val selected: Boolean,
    /** null: "altyazı kapalı" seçeneği. */
    val group: Tracks.Group?,
    val index: Int,
)

/** Yalnızca videoda gerçekten bulunan ve cihazın oynatabildiği parçalar listelenir. */
object TrackOptions {
    private class Candidate(val group: Tracks.Group, val index: Int, val format: Format, val selected: Boolean)

    private fun candidates(tracks: Tracks, type: Int): List<Candidate> {
        val result = ArrayList<Candidate>()
        for (group in tracks.groups) {
            if (group.type != type) continue
            for (i in 0 until group.length) {
                if (group.isTrackSupported(i)) {
                    result.add(Candidate(group, i, group.getTrackFormat(i), group.isTrackSelected(i)))
                }
            }
        }
        return result
    }

    fun audio(tracks: Tracks, byLanguage: Boolean): List<TrackOption> {
        val list = candidates(tracks, C.TRACK_TYPE_AUDIO)
        if (byLanguage) {
            return list.groupBy { it.format.language.orEmpty().ifEmpty { "und" } }.map { (language, same) ->
                val first = same.first()
                TrackOption(
                    C.TRACK_TYPE_AUDIO, languageName(language, "Varsayılan ses", I18n.lang.locale),
                    same.any { it.selected }, first.group, first.index,
                )
            }
        }
        return list.mapIndexed { n, c ->
            TrackOption(C.TRACK_TYPE_AUDIO, audioDescription(c.format, n), c.selected, c.group, c.index)
        }
    }

    fun subtitles(tracks: Tracks, disabled: Boolean): List<TrackOption> {
        val list = candidates(tracks, C.TRACK_TYPE_TEXT)
        if (list.isEmpty()) return emptyList()
        val anySelected = !disabled && list.any { it.selected }
        return listOf(TrackOption(C.TRACK_TYPE_TEXT, "Altyazı kapalı", !anySelected, null, 0)) +
            list.mapIndexed { n, c ->
                TrackOption(C.TRACK_TYPE_TEXT, name(c.format, n), c.selected && !disabled, c.group, c.index)
            }
    }

    private fun name(format: Format, n: Int): String {
        val language = languageName(format.language, "", I18n.lang.locale)
        val label = format.label.orEmpty()
        return when {
            language.isNotEmpty() && label.isNotEmpty() && !label.equals(language, true) -> "$language ($label)"
            language.isNotEmpty() -> language
            label.isNotEmpty() -> label
            else -> "Parça ${n + 1}"
        }
    }

    private fun audioDescription(format: Format, n: Int): String {
        val details = listOfNotNull(
            when (format.channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                6 -> "5.1"
                8 -> "7.1"
                else -> null
            },
            when (format.sampleMimeType) {
                MimeTypes.AUDIO_AC3 -> "AC3"
                MimeTypes.AUDIO_E_AC3 -> "E-AC3"
                MimeTypes.AUDIO_AAC -> "AAC"
                else -> null
            },
        )
        return name(format, n) + if (details.isEmpty()) "" else "  •  " + details.joinToString(" ")
    }
}
