package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.model.settings.SettingValue
import java.io.File
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class RestoredSettingsBindingsTest {
    @Test fun colorStyleBindingReadsAndPersistsSelectionIndependently() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences(mutableMapOf("color_style" to 1))
            val settings = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val binding = indexedSettingBindings(settings).getValue("color_style")
            assertEquals(SettingValue.Number(1), binding.read())
            binding.write(SettingValue.Number(0))
            assertEquals(SettingValue.Number(0), binding.read())
            assertEquals(0, prefs.values["color_style"])
            binding.write(SettingValue.Number(2))
            assertEquals(SettingValue.Number(0), binding.read())
            assertEquals(0, prefs.values["color_style"])
            assertEquals(1, settings.designStyle)
            assertEquals(2, settings.interfaceStyle)
        } finally { scope.cancel() }
    }

    @Test fun restoredRowsReadExistingPreferencesAndKeepExitFlagsConsistent() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            // 模拟已完成一次性默认值迁移后，用户重新启用Web推荐的配置。
            val prefs = MemorySettingsPreferences(mutableMapOf("recommend_web_migrated_36" to true, "recommend_app_v2" to true, "recommend_web" to true, "home_card_style" to 1, "exit_video_control" to 0,
                "disc_breath_enabled" to true, "disc_breath_cover_color" to true, "stop_on_video_page_exit" to true))
            val original = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val bindings = indexedSettingBindings(original)
            assertEquals(SettingValue.Number(1), bindings.getValue("home_card_style").read())
            assertEquals(SettingValue.Number(0), bindings.getValue("exit_video_control").read())
            assertEquals(SettingValue.Flag(true), bindings.getValue("disc_breath_enabled").read())
            assertEquals(SettingValue.Flag(true), bindings.getValue("disc_breath_cover_color").read())
            assertEquals(SettingValue.Flag(true), bindings.getValue("recommend_web").read())
            bindings.getValue("recommend_web").write(SettingValue.Flag(false))
            assertEquals(false, prefs.values["recommend_web"])
            val continued = bindings.getValue("show_disc_after_video")
            assertEquals(SettingValue.Flag(false), continued.read())
            continued.write(SettingValue.Flag(true))
            assertTrue(original.showDiscAfterVideo)
            assertFalse(original.stopOnVideoPageExit)
            continued.write(SettingValue.Flag(false))
            assertFalse(original.showDiscAfterVideo)
            assertTrue(original.stopOnVideoPageExit)
            bindings.getValue("exit_video_control").write(SettingValue.Number(1))
            assertEquals(1, prefs.values["exit_video_control"])
            bindings.getValue("home_card_style").write(SettingValue.Number(0))
            assertEquals(0, prefs.values["home_card_style"])
        } finally { scope.cancel() }
    }

    @Test fun bottomBarRaiseIsExposedInSettingsIndexAndPersists() {
        val indexFile = listOf(File("src/main/assets/settings-index.json"), File("app/src/main/assets/settings-index.json"))
            .first { it.exists() }
        val raw = indexFile.readText()
        assertTrue(raw.contains("\"pref_name\": \"bottom_bar_raise\""))
        assertTrue(raw.contains("\"title\": \"抬高底栏\""))

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val prefs = MemorySettingsPreferences()
            val settings = SettingsStateHolder.create(prefs, TestHistoryCodec, scope)
            val binding = indexedSettingBindings(settings).getValue("bottom_bar_raise")
            assertEquals(SettingValue.Flag(false), binding.read())
            binding.write(SettingValue.Flag(true))
            assertEquals(true, prefs.values["bottom_bar_raise"])
            assertTrue(settings.bottomBarRaise)
            binding.write(SettingValue.Flag(false))
            assertEquals(false, prefs.values["bottom_bar_raise"])
            assertFalse(settings.bottomBarRaise)
        } finally { scope.cancel() }
    }
}
