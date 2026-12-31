package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.domain.buffering.DEFAULT_ADAPTIVE_BUFFERING
import com.aritxonly.bdfun.core.model.settings.*

private const val ADAPTIVE_BUFFERING_KEY = "adaptive_buffering_v2"
private const val TUNNELED_PLAYBACK_KEY = "tunneled_playback"
private const val DEFAULT_AUDIO_ONLY_MODE_KEY = "default_audio_only_mode"

internal fun normalizeHardwareDecoderMode(mode: Int): Int = when (mode) {
    2 -> 1
    else -> mode.coerceIn(0, 3)
}

internal class PlaybackSettingsStateHolder(
    prefs: SettingsPreferences,
    values: SettingsValuesStateHolder,
    floats: FloatSettingsWriter,
    codec: SearchHistoryCodec,
) : SettingsGroupStateHolder(prefs, values, floats, codec), PlaybackSettings {
    private val adaptiveBufferingState = stateCell(
        "adaptiveBufferingState",
        prefs.getBoolean(ADAPTIVE_BUFFERING_KEY, DEFAULT_ADAPTIVE_BUFFERING),
    )
    override var adaptiveBuffering: Boolean
        get() = adaptiveBufferingState.value
        set(value) {
            adaptiveBufferingState.value = value
            prefs.edit().putBoolean(ADAPTIVE_BUFFERING_KEY, value).apply()
        }

    // 默认清晰度按网络类型分两档；旧 quality 键由迁移一次性写入，之后只读它做兼容。
    private val qualitySettings = PlaybackQualitySettings(prefs) { key, initial -> stateCell(key, initial) }
    private val lowPowerState = stateCell("lowPowerState", prefs.getBoolean("low_power", false))
    private val autoRotateState = stateCell("autoRotateState", prefs.getBoolean("auto_rotate", true))
    private val defaultVideoCommentsState = stateCell("defaultVideoCommentsState", prefs.getBoolean("default_video_comments", false))
    override var defaultVideoComments: Boolean
        get() = defaultVideoCommentsState.value
        set(value) { defaultVideoCommentsState.value = value; prefs.edit().putBoolean("default_video_comments", value).apply() }
    private val portraitVideoFullscreenPortraitState = stateCell(
        "portraitVideoFullscreenPortraitState",
        prefs.getBoolean("portrait_video_fullscreen_portrait", true),
    )
    private val portraitEntryState = stateCell("portraitEntryState", prefs.getBoolean("show_portrait_entry", true))
    override var showPortraitEntry: Boolean
        get() = portraitEntryState.value
        set(value) {
            portraitEntryState.value = value
            prefs.edit().putBoolean("show_portrait_entry", value).apply()
        }

    private val immersiveStatusState = stateCell("immersiveStatusState", prefs.getBoolean("immersive_status", false))
    private val decoderState = stateCell(
        "decoderState",
        normalizeHardwareDecoderMode(prefs.getInt("decoder_mode", 0)),
    )
    private val tunneledPlaybackState = stateCell(
        "tunneledPlaybackState",
        prefs.getBoolean(TUNNELED_PLAYBACK_KEY, DEFAULT_TUNNELED_PLAYBACK),
    )
    private val defaultAudioOnlyModeState = stateCell(
        "defaultAudioOnlyModeState",
        prefs.getInt(DEFAULT_AUDIO_ONLY_MODE_KEY, DEFAULT_AUDIO_ONLY_MODE).coerceIn(0, 2),
    )
    private val codecPreferenceState = stateCell(
        "codecPreferenceState",
        prefs.getString("codec_preference", "auto") ?: "auto",
    )
    private val cdnServiceState = stateCell(
        "cdnServiceState",
        prefs.getString("cdn_service", BASE_CDN_ID) ?: BASE_CDN_ID,
    )
    private val subtitlesEnabledState = stateCell(
        "subtitlesEnabledState",
        prefs.getBoolean("subtitles_enabled", false),
    )

    private val backgroundPipState = stateCell("backgroundPipState", prefs.getBoolean("background_pip", false))
    private val pipSubtitlesState = stateCell("pipSubtitlesState", prefs.getBoolean("pip_subtitles", true))
    private val pipDanmakuState = stateCell("pipDanmakuState", prefs.getBoolean("pip_danmaku", true))
    private val backgroundPlayState = stateCell("backgroundPlayState", prefs.getBoolean("background_play", false))
    private val showDiscAfterVideoState =
        stateCell("showDiscAfterVideoState", prefs.getBoolean("show_disc_after_video", false))
    private val exitVideoControlState =
        stateCell("exitVideoControlState", prefs.getInt("exit_video_control", 1))
    private val discBreathEnabledState =
        stateCell("discBreathEnabledState", prefs.getBoolean("disc_breath_enabled", false))
    private val discBreathCoverColorState =
        stateCell("discBreathCoverColorState", prefs.getBoolean("disc_breath_cover_color", false))
    private val autoPlayState = stateCell("autoPlayState", prefs.getBoolean("auto_play", true))
    private val autoFullscreenState = stateCell("autoFullscreenState", prefs.getBoolean("auto_fullscreen", false))
    private val autoExitFullscreenState =
        stateCell("autoExitFullscreenState", prefs.getBoolean("auto_exit_fullscreen", false))
    private val autoPlayNextState = stateCell("autoPlayNextState", prefs.getBoolean("auto_play_next", true))
    private val loopModeState = stateCell("loopModeState", prefs.getInt("loop_mode", 0))
    private val dynamicAutoPlayState = stateCell("dynamicAutoPlayState", prefs.getBoolean("dynamic_auto_play", true))
    private val dynamicAutoPlayMutedState =
        stateCell("dynamicAutoPlayMutedState", prefs.getBoolean("dynamic_auto_play_muted", true))
    private val dynamicAutoPlayQualityState =
        stateCell("dynamicAutoPlayQualityState", prefs.getInt("dynamic_auto_play_quality", 64))
    private val btLatencyEnabledState = stateCell("btLatencyEnabledState", prefs.getBoolean("bt_latency_enabled", false))
    private val loudnessEqState = stateCell("loudnessEqState", prefs.getBoolean("loudness_eq", false))
    private val resumePlaybackState = stateCell("resumePlaybackState", prefs.getBoolean("resume_playback", true))
    private val gestureBrightnessVolumeState =
        stateCell("gestureBrightnessVolumeState", prefs.getBoolean("gesture_brightness_volume", true))
    private val gestureCenterFullscreenState =
        stateCell("gestureCenterFullscreenState", prefs.getBoolean("gesture_center_fullscreen", false))
    private val gestureBoostSwipeState =
        stateCell("gestureBoostSwipeState", prefs.getBoolean("gesture_boost_swipe", false))
    private val boostDefaultSpeedState =
        stateCell("boostDefaultSpeedState", prefs.getFloat("boost_default_speed", 3f))
    private val defaultPlaybackSpeedState =
        stateCell("defaultPlaybackSpeedState", prefs.getFloat("default_playback_speed", 1f))
    private val showFullscreenTimeState = stateCell("showFullscreenTimeState", prefs.getBoolean("show_fullscreen_time", true))
    private val showFullscreenRecommendationsState = stateCell(
        "showFullscreenRecommendationsState", prefs.getBoolean("show_fullscreen_recommendations", true))
    private val showFullscreenActionsState =
        stateCell("showFullscreenActionsState", prefs.getBoolean("show_fullscreen_actions", true))
    private val progressBarModeState = stateCell("progressBarModeState", prefs.getInt("progress_bar_mode", 0))
    private val chapterProgressAlwaysVisibleState = stateCell(
        "chapterProgressAlwaysVisibleState", prefs.getBoolean("chapter_progress_always_visible", true))

    override var chapterProgressAlwaysVisible: Boolean
        get() = chapterProgressAlwaysVisibleState.value
        set(value) {
            chapterProgressAlwaysVisibleState.value = value
            prefs.edit().putBoolean("chapter_progress_always_visible", value).apply()
        }

    private val sponsorSkipModeState = stateCell("sponsorSkipModeState", prefs.getInt("sponsor_skip_mode", 1))
    private val btLatencyMsState = stateCell("btLatencyMsState", prefs.getInt("bt_latency_ms", 100))

    override var qualityPreference: Int by qualitySettings.legacy
    override var wifiQualityPreference: Int by qualitySettings.wifi
    override var cellularQualityPreference: Int by qualitySettings.cellular
    override var audioQualityPreference: Int by qualitySettings.audioQuality

    override var lowPower: Boolean
        get() = lowPowerState.value
        set(value) {
            lowPowerState.value = value
            prefs.edit().putBoolean("low_power", value).apply()
        }

    override var autoRotate: Boolean
        get() = autoRotateState.value
        set(value) {
            autoRotateState.value = value
            prefs.edit().putBoolean("auto_rotate", value).apply()
        }

    override var portraitVideoFullscreenPortrait: Boolean
        get() = portraitVideoFullscreenPortraitState.value
        set(value) { portraitVideoFullscreenPortraitState.value = value; prefs.edit().putBoolean("portrait_video_fullscreen_portrait", value).apply() }

    override var videoImmersiveStatusBar: Boolean
        get() = immersiveStatusState.value
        set(value) {
            immersiveStatusState.value = value
            prefs.edit().putBoolean("immersive_status", value).apply()
        }

    override var backgroundPlay: Boolean
        get() = backgroundPlayState.value
        set(value) {
            backgroundPlayState.value = value
            prefs.edit().putBoolean("background_play", value).apply()
        }

    override var backgroundPip: Boolean
        get() = backgroundPipState.value
        set(value) { backgroundPipState.value = value; prefs.edit().putBoolean("background_pip", value).apply() }

    override var pipSubtitles: Boolean
        get() = pipSubtitlesState.value
        set(value) { pipSubtitlesState.value = value; prefs.edit().putBoolean("pip_subtitles", value).apply() }

    override var pipDanmaku: Boolean
        get() = pipDanmakuState.value
        set(value) { pipDanmakuState.value = value; prefs.edit().putBoolean("pip_danmaku", value).apply() }

    override var stopOnVideoPageExit: Boolean
        get() = !showDiscAfterVideo
        set(value) { showDiscAfterVideo = !value }

    override var continueAfterVideoExit: Boolean
        get() = showDiscAfterVideo
        set(value) { showDiscAfterVideo = value }

    override var showDiscAfterVideo: Boolean
        get() = showDiscAfterVideoState.value
        set(value) { showDiscAfterVideoState.value = value; prefs.edit().putBoolean("show_disc_after_video", value).apply() }
    override var exitVideoControl: Int
        get() = exitVideoControlState.value
        set(value) { exitVideoControlState.value = value; prefs.edit().putInt("exit_video_control", value).apply() }
    override var discBreathEnabled: Boolean
        get() = discBreathEnabledState.value
        set(value) { discBreathEnabledState.value = value; prefs.edit().putBoolean("disc_breath_enabled", value).apply() }
    override var discBreathCoverColor: Boolean
        get() = discBreathCoverColorState.value
        set(value) { discBreathCoverColorState.value = value; prefs.edit().putBoolean("disc_breath_cover_color", value).apply() }
    override var subtitlesEnabled: Boolean
        get() = subtitlesEnabledState.value
        set(value) { subtitlesEnabledState.value = value; prefs.edit().putBoolean("subtitles_enabled", value).apply() }
    override var autoPlay: Boolean
        get() = autoPlayState.value
        set(value) { autoPlayState.value = value; prefs.edit().putBoolean("auto_play", value).apply() }
    override var autoFullscreen: Boolean
        get() = autoFullscreenState.value
        set(value) { autoFullscreenState.value = value; prefs.edit().putBoolean("auto_fullscreen", value).apply() }
    override var autoExitFullscreen: Boolean
        get() = autoExitFullscreenState.value
        set(value) { autoExitFullscreenState.value = value; prefs.edit().putBoolean("auto_exit_fullscreen", value).apply() }
    override var autoPlayNext: Boolean
        get() = autoPlayNextState.value
        set(value) { autoPlayNextState.value = value; prefs.edit().putBoolean("auto_play_next", value).apply() }

    override var loopMode: Int
        get() = loopModeState.value.coerceIn(0, 2)
        set(value) {
            val mode = value.coerceIn(0, 2)
            loopModeState.value = mode
            prefs.edit().putInt("loop_mode", mode).apply()
        }

    override var dynamicAutoPlay: Boolean
        get() = dynamicAutoPlayState.value
        set(value) {
            dynamicAutoPlayState.value = value
            prefs.edit().putBoolean("dynamic_auto_play", value).apply()
        }

    override var dynamicAutoPlayMuted: Boolean
        get() = dynamicAutoPlayMutedState.value
        set(value) {
            dynamicAutoPlayMutedState.value = value
            prefs.edit().putBoolean("dynamic_auto_play_muted", value).apply()
        }

    override var dynamicAutoPlayQuality: Int
        get() = dynamicAutoPlayQualityState.value
        set(value) {
            dynamicAutoPlayQualityState.value = value
            prefs.edit().putInt("dynamic_auto_play_quality", value).apply()
        }

    override var bluetoothLatencyEnabled: Boolean
        get() = btLatencyEnabledState.value
        set(value) {
            btLatencyEnabledState.value = value
            prefs.edit().putBoolean("bt_latency_enabled", value).apply()
        }

    override var loudnessEq: Boolean
        get() = loudnessEqState.value
        set(value) {
            loudnessEqState.value = value
            prefs.edit().putBoolean("loudness_eq", value).apply()
        }

    override var resumePlayback: Boolean
        get() = resumePlaybackState.value
        set(value) {
            resumePlaybackState.value = value
            prefs.edit().putBoolean("resume_playback", value).apply()
        }

    override var gestureBrightnessVolume: Boolean
        get() = gestureBrightnessVolumeState.value
        set(value) {
            gestureBrightnessVolumeState.value = value
            prefs.edit().putBoolean("gesture_brightness_volume", value).apply()
        }

    override var gestureCenterFullscreen: Boolean
        get() = gestureCenterFullscreenState.value
        set(value) {
            gestureCenterFullscreenState.value = value
            prefs.edit().putBoolean("gesture_center_fullscreen", value).apply()
        }

    override var gestureBoostSwipe: Boolean
        get() = gestureBoostSwipeState.value
        set(value) {
            gestureBoostSwipeState.value = value
            prefs.edit().putBoolean("gesture_boost_swipe", value).apply()
        }

    override var defaultPlaybackSpeed: Float
        get() = defaultPlaybackSpeedState.value.coerceIn(0.5f, 3f)
        set(value) {
            defaultPlaybackSpeedState.value = value.coerceIn(0.5f, 3f)
            prefs.edit().putFloat("default_playback_speed", defaultPlaybackSpeedState.value).apply()
        }

    override var boostDefaultSpeed: Float
        get() = boostDefaultSpeedState.value.coerceIn(1f, 5f)
        set(value) {
            boostDefaultSpeedState.value = value.coerceIn(1f, 5f)
            prefs.edit().putFloat("boost_default_speed", boostDefaultSpeedState.value).apply()
        }

    override var showFullscreenTime: Boolean
        get() = showFullscreenTimeState.value
        set(value) {
            showFullscreenTimeState.value = value
            prefs.edit().putBoolean("show_fullscreen_time", value).apply()
        }

    override var showFullscreenRecommendations: Boolean
        get() = showFullscreenRecommendationsState.value
        set(value) {
            showFullscreenRecommendationsState.value = value
            prefs.edit().putBoolean("show_fullscreen_recommendations", value).apply()
        }

    override var showFullscreenActions: Boolean
        get() = showFullscreenActionsState.value
        set(value) {
            showFullscreenActionsState.value = value
            prefs.edit().putBoolean("show_fullscreen_actions", value).apply()
        }

    override var progressBarMode: Int
        get() = progressBarModeState.value.coerceIn(0, 3)
        set(value) {
            progressBarModeState.value = value.coerceIn(0, 3)
            prefs.edit().putInt("progress_bar_mode", progressBarModeState.value).apply()
        }

    override var sponsorSkipMode: Int
        get() = sponsorSkipModeState.value.coerceIn(0, 2)
        set(value) {
            sponsorSkipModeState.value = value.coerceIn(0, 2)
            prefs.edit().putInt("sponsor_skip_mode", sponsorSkipModeState.value).apply()
        }

    override var bluetoothLatencyMs: Int
        get() = btLatencyMsState.value
        set(value) {
            btLatencyMsState.value = value.coerceIn(50, 300)
            prefs.edit().putInt("bt_latency_ms", btLatencyMsState.value).apply()
        }

    override var decoderMode: Int
        get() = normalizeHardwareDecoderMode(decoderState.value)
        set(value) {
            decoderState.value = normalizeHardwareDecoderMode(value)
            prefs.edit().putInt("decoder_mode", decoderState.value).apply()
        }

    override var tunneledPlayback: Boolean
        get() = tunneledPlaybackState.value
        set(value) {
            tunneledPlaybackState.value = value
            prefs.edit().putBoolean(TUNNELED_PLAYBACK_KEY, value).apply()
        }

    override var defaultAudioOnlyMode: Int
        get() = defaultAudioOnlyModeState.value.coerceIn(0, 2)
        set(value) {
            defaultAudioOnlyModeState.value = value.coerceIn(0, 2)
            prefs.edit().putInt(DEFAULT_AUDIO_ONLY_MODE_KEY, defaultAudioOnlyModeState.value).apply()
        }

    override var codecPreference: String
        get() = codecPreferenceState.value
        set(value) {
            codecPreferenceState.value = value
            prefs.edit().putString("codec_preference", value).apply()
        }

    override var cdnService: String
        get() = cdnServiceState.value
        set(value) {
            cdnServiceState.value = value
            prefs.edit().putString("cdn_service", value).apply()
        }
}
