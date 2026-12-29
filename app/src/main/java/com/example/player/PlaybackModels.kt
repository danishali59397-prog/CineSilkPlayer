package com.example.player

import androidx.compose.ui.graphics.Color

enum class AspectRatioMode(val id: String, val label: String) {
    FIT("fit", "Fit"),
    FILL("fill", "Fill"),
    CROP("crop", "Zoom"),
    RATIO_16_9("16_9", "16:9"),
    STRETCH("stretch", "Stretch");

    fun next(): AspectRatioMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }

    companion object {
        fun fromId(id: String): AspectRatioMode = entries.firstOrNull { it.id == id } ?: FIT
    }
}

enum class VisualProfile(val id: String, val label: String, val description: String) {
    NORMAL("normal", "Normal", "Original unmodified colors"),
    CINEMA("cinema", "Cinema", "Balanced filmic contrast & subtle warmth"),
    VIVID("vivid", "Vivid", "Richer highlights and crisp saturation"),
    OLED_DEEP("oled_deep", "OLED Deep", "Deeper shadows for pure OLED contrast"),
    WARM_EYE_CARE("warm_eye_care", "Warm Eye-Care", "Gentle low-blue-light filter for night viewing");

    companion object {
        fun fromId(id: String): VisualProfile = entries.firstOrNull { it.id == id } ?: NORMAL
    }
}

data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val textColorArgb: Int = 0xFFFFFFFF.toInt(),
    val bgOpacity: Float = 0.55f,
    val hasShadow: Boolean = true,
    val delayMs: Int = 0
) {
    val textColor: Color get() = Color(textColorArgb)
}

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String
)

data class TrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String,
    val isSelected: Boolean,
    val isOffOption: Boolean = false
)

enum class SleepTimerOption(val label: String, val minutes: Int) {
    OFF("Off", 0),
    MIN_15("15 min", 15),
    MIN_30("30 min", 30),
    MIN_45("45 min", 45),
    MIN_60("60 min", 60),
    MIN_90("90 min", 90)
}

data class PlaybackUiState(
    val mediaUri: String? = null,
    val title: String = "",
    val subtitle: String = "",
    val isVideo: Boolean = true,
    val isStream: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isEnded: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val isHolding2x: Boolean = false,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val externalSubtitleCues: List<SubtitleCue> = emptyList(),
    val externalSubtitleName: String? = null,
    val activeCueText: String = "",
    val secondarySubtitleCues: List<SubtitleCue> = emptyList(),
    val secondarySubtitleName: String? = null,
    val activeSecondaryCueText: String = "",
    val audioSessionId: Int = 0,
    val videoFrameRate: Float = 0f,
    val hasNextInQueue: Boolean = false,
    val hasPrevInQueue: Boolean = false,
    val nextEpisodeTitle: String? = null,
    val nextEpisodeCountdownSec: Int? = null,
    val sleepTimerRemainingSec: Int? = null,
    val sleepFadeDimmerAlpha: Float = 0f,
    val abStartMs: Long? = null,
    val abEndMs: Long? = null,
    val isAudioOnlyMode: Boolean = false,
    val isQuickHearActive: Boolean = false,
    val isSmartReplayActive: Boolean = false,
    val ambientKnockPulse: Boolean = false,
    val chapters: List<ChapterMarker> = emptyList(),
    val lyricLines: List<LyricLine> = emptyList(),
    val activeLyricIndex: Int = -1,
    val artworkUri: String? = null,
    val liveReconnectAttempt: Int = 0,
    val errorMessage: String? = null
) {
    val progressFraction: Float
        get() = if (durationMs > 0L) (currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val bufferedFraction: Float
        get() = if (durationMs > 0L) (bufferedPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val hasAbLoop: Boolean get() = abStartMs != null && abEndMs != null && abEndMs > abStartMs
}
