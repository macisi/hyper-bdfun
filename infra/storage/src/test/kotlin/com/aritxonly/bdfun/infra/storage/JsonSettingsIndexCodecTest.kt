package com.aritxonly.bdfun.infra.storage

import com.aritxonly.bdfun.core.domain.*
import com.aritxonly.bdfun.core.model.settings.*
import org.junit.Assert.*
import org.junit.Test

class JsonSettingsIndexCodecTest {
    private val codec = JsonSettingsIndexCodec()
    private fun json(setting: String) = """[{"name":"播放","route":"settings/playback","groups":[{"title":"声音","settings":[$setting]}]}]"""
    private val flag = """{"pref_name":"background_play","type":"boolean","title":"后台播放","subtitle":"允许离开视频后播放","default":true}"""

    @Test fun preservesStoredKeyAndDefault() {
        val result = codec.decode(json(flag)) as SettingsIndexImport.Success
        val entry = result.categories.single().groups.single().settings.single()
        assertEquals("background_play", entry.prefName)
        assertEquals(SettingValue.Flag(true), entry.default)
    }

    @Test fun rejectsInvalidIndexAtomically() {
        listOf(json("$flag,$flag"), json(flag.replace("true", "1")),
            json(flag.replace("boolean", "unknown")), json(flag.replace("true", "null")),
            "[]", "not JSON", json(flag.replace("后台播放", ""))).forEach {
            assertTrue(it, codec.decode(it) is SettingsIndexImport.Invalid)
        }
    }

    @Test fun selectRequiresActualValueNotPosition() {
        val raw = """{"pref_name":"quality","type":"select","title":"清晰度","default":64,"options":[{"title":"720P","value":64},{"title":"1080P","value":80}]}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        val index = SettingsIndex(result.categories)
        val setting = index.settings.getValue("quality")
        assertTrue(index.accepts(setting, SettingValue.Number(80)))
        assertFalse(index.accepts(setting, SettingValue.Number(1)))
        assertTrue(codec.decode(json(raw.replace("\"default\":64", "\"default\":32"))) is SettingsIndexImport.Invalid)
    }

    @Test fun searchesAllWordsAndScopesByCategory() {
        val index = SettingsIndex((codec.decode(json(flag)) as SettingsIndexImport.Success).categories)
        assertEquals(1, index.search("  声音  后台 ").size)
        assertEquals(1, index.search("BACKGROUND_PLAY").size)
        assertEquals(0, index.search("后台", "settings/appearance").size)
        assertEquals(0, index.search(" ").size)
        assertEquals(0, index.search("不存在").size)
    }

    @Test fun keepsComponentAndVisibilityMetadata() {
        val raw = """{"pref_name":"font_scale","type":"font_scale","title":"全局字号","default":1.0}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        assertEquals("font_scale", result.categories.single().groups.single().settings.single().type)
        val action = """{"pref_name":"logs","type":"action","storage":"none","visible_when":"debug","title":"日志抓取","default":""}"""
        val entry = (codec.decode(json(action)) as SettingsIndexImport.Success).categories.single().groups.single().settings.single()
        assertEquals("none", entry.storage)
        assertEquals("debug", entry.visibleWhen)
    }

    @Test fun numericFormattingDoesNotChangeComponentValueTypes() {
        val raw = """{"pref_name":"speed","type":"dropdown","value_type":"decimal","title":"倍速","default":1,"options":[{"title":"1×","value":1},{"title":"1.5×","value":1.5}]}"""
        val result = codec.decode(json(raw)) as SettingsIndexImport.Success
        val setting = result.categories.single().groups.single().settings.single()
        assertEquals(SettingValue.Decimal(1f), setting.default)
        assertEquals(SettingValue.Decimal(1.5f), setting.options[1].value)
        val file = java.io.File("../../app/src/main/assets/settings-index.json")
        val original = codec.decode(file.readText()) as SettingsIndexImport.Success
        val serialized = codec.decode(org.json.JSONArray(file.readText()).toString()) as SettingsIndexImport.Success
        assertEquals(original.categories, serialized.categories)
    }

    @Test fun logoutCanOnlyBeImportedAsARootFooterAction() {
        val raw = """{"pref_name":"logout","type":"action","storage":"none","visible_when":"logged_in","title":"退出登录","default":""}"""
        assertTrue(codec.decode(json(raw)) is SettingsIndexImport.Invalid)
        val footer = json(raw).replace("\"route\":\"settings/playback\"", "\"route\":\"settings/account\",\"layout\":\"root_footer\"")
        assertTrue(codec.decode(footer) is SettingsIndexImport.Success)
    }

    @Test fun bundledIndexIsValid() {
        val file = java.io.File("../../app/src/main/assets/settings-index.json")
        val result = codec.decode(file.readText())
        assertTrue(result.toString(), result is SettingsIndexImport.Success)
        val index = SettingsIndex((result as SettingsIndexImport.Success).categories)
        // 索引项总数：新增桌面图标 `app_icon` 后为 99 项；增删设置时同步更新这里。
        assertEquals(99, index.settings.size)
        assertEquals(SettingValue.Number(0), index.settings.getValue("color_style").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("app_icon").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("main_swipe_mode").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("wide_dock_alignment").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("pip_subtitles").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("pip_danmaku").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("recent_likes").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("subscriptions").default)
        assertEquals(SettingValue.Flag(true), index.settings.getValue("following").default)
        assertFalse(index.settings.containsKey("pgc_follow"))
        assertEquals(SettingValue.Flag(false), index.settings.getValue("default_video_comments").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("dynamic_default_tab").default)
        assertFalse(index.settings.containsKey("developer_aritx"))
        assertFalse(index.settings.containsKey("developer_teak"))
        assertFalse(index.settings.containsKey("contributor_xubu"))
        assertFalse(index.settings.containsKey("contributor_maochenyu"))
        assertFalse(index.settings.containsKey("show_comment_count"))
        assertFalse(index.settings.containsKey("design_style"))
        assertFalse(index.settings.containsKey("interface_style"))
        val reasonDisplay = index.settings.getValue("show_recommendation_tags")
        assertEquals("switch", reasonDisplay.type)
        assertEquals("视频推荐理由显示", reasonDisplay.title)
        // v2.3.0 设置精简后，这三项不再出现在设置索引中；偏好字段仍保留用于旧配置兼容。
        assertFalse(index.settings.containsKey("adaptive_buffering"))
        assertFalse(index.settings.containsKey("decoder_mode"))
        assertFalse(index.settings.containsKey("tunneled_playback"))
        assertEquals(SettingValue.Flag(true), index.settings.getValue("auto_play_next").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("loop_mode").default)
        assertEquals(SettingValue.Number(0), index.settings.getValue("default_audio_only_mode").default)
        val dmHighRefresh = index.settings.getValue("dm_low_refresh")
        assertEquals(SettingValue.Flag(true), dmHighRefresh.default)
        assertTrue(dmHighRefresh.inverted)
    }
}
