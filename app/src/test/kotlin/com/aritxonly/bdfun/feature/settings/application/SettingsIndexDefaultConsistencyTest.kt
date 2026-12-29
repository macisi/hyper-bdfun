package com.aritxonly.bdfun.feature.settings.application

import com.aritxonly.bdfun.core.domain.SettingsIndex
import com.aritxonly.bdfun.core.domain.SettingsIndexImport
import com.aritxonly.bdfun.infra.storage.JsonSettingsIndexCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 保证 settings-index.json 的 default 与 SettingsStateHolder 初始默认值严格一致。
 * 已知历史漂移锁在 KNOWN_DEFAULT_DRIFT 中；只允许减少，不允许新增。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class SettingsIndexDefaultConsistencyTest {
    private val knownDefaultDrift = setOf(
        "cdn_service",
        "gesture_center_fullscreen",
        "gesture_boost_swipe",
    )

    @Test fun settingsIndexDefaultsMatchStateHolderDefaults() {
        val indexFile = listOf(
            File("src/main/assets/settings-index.json"),
            File("app/src/main/assets/settings-index.json"),
        ).firstOrNull { it.isFile } ?: error("找不到 settings-index.json")

        val decoded = JsonSettingsIndexCodec().decode(indexFile.readText(Charsets.UTF_8))
        assertTrue(decoded.toString(), decoded is SettingsIndexImport.Success)
        val index = SettingsIndex((decoded as SettingsIndexImport.Success).categories)

        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val holder = SettingsStateHolder.create(MemorySettingsPreferences(), TestHistoryCodec, scope)
            val bindings = indexedSettingBindings(holder)
            val actualDrifts = linkedMapOf<String, String>()

            index.settings.values
                .filter { it.storage == "settings" }
                .forEach { entry ->
                    val binding = bindings.getValue(entry.prefName)
                    val initial = binding.read()
                    if (initial != entry.default) {
                        actualDrifts[entry.prefName] = "index=${entry.default}, holder=$initial"
                    }
                }

            assertEquals(
                "settings-index.json 与 SettingsStateHolder 默认值不一致（新增漂移需修复，已修复需同步清空 knownDefaultDrift）：$actualDrifts",
                knownDefaultDrift,
                actualDrifts.keys,
            )
        } finally {
            scope.cancel()
        }
    }
}
