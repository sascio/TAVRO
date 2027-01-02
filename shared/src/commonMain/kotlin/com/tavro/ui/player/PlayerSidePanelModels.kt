// Expert P round4 (sascio): K2 slice, verbatim from :app PlayerSidePanel.kt:93-112.
// Pure enums, zero deps. PlayerSidePanel composable itself stays K7.
// PR #77 combine: exclude these declarations from the PlayerSidePanel copy.
// Compile UNVERIFIED; CI is the gate.
package com.tavro.ui.player

enum class PlayerSidePanelType {
    NONE,
    SPEED,
    AUDIO_SUBTITLES,
    AUDIO,
    SUBTITLES,
    SETTINGS,
    SLEEP_TIMER,
    SOURCES,
    VIDEO_QUALITY
}

enum class SidePanelTab(val label: String) {
    AUDIO_SUBTITLES("Audio & Subtitles"),
    VIDEO_QUALITY("Video Quality"),
    STREAM_SOURCES("Stream Sources"),
    SPEED("Speed"),
    SLEEP_TIMER("Sleep Timer")
}

