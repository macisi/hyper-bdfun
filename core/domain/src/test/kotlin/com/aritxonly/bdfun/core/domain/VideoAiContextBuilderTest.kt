package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.core.model.video.DanmakuItem
import com.aritxonly.bdfun.core.model.video.SubtitleCue
import com.aritxonly.bdfun.core.model.video.VideoAiSummary
import com.aritxonly.bdfun.core.model.video.VideoAiSummarySection
import com.aritxonly.bdfun.core.model.video.VideoChapter
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoDetailCounts
import com.aritxonly.bdfun.core.model.video.VideoDetailInfo
import com.aritxonly.bdfun.core.model.video.VideoDetailOwner
import com.aritxonly.bdfun.core.model.video.VideoTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoAiContextBuilderTest {

    private fun sampleDetail() = VideoDetail(
        bvid = "BV1test12345",
        aid = 1001L,
        title = "HyperOS 4 深度实测：续航与流畅度\"全解析\"",
        cover = "https://example.com/c.jpg",
        desc = "详细实测数据见简介\n包含续航与温控对比",
        owner = VideoDetailOwner("极客测试君", "", 88L, "专注硬核测评"),
        counts = VideoDetailCounts(120_000, 300, 5000, 1200, 2000, 300, 420),
        info = VideoDetailInfo(
            pubdate = 1_766_000_000L,
            duration = 620,
            cid = 2002L,
            tname = "数码",
            pages = emptyList(),
            copyright = 1,
        ),
    )

    @Test
    fun compressesSubtitlesByChapterAndInterval() {
        val chapters = listOf(
            VideoChapter("开箱上手", 0L, 45_000L, null),
            VideoChapter("续航实测", 45_000L, 120_000L, null),
        )
        val cues = listOf(
            SubtitleCue(1_000L, 4_000L, "大家好"),
            SubtitleCue(5_000L, 9_000L, "今天看外观"),
            SubtitleCue(50_000L, 54_000L, "五小时续航开始"),
            SubtitleCue(90_000L, 95_000L, "最终剩余百分之二十"),
        )
        val result = compressSubtitleCues(cues, chapters, anchorIntervalSec = 30)
        assertTrue(result.contains("### [00:00] 开箱上手"))
        assertTrue(result.contains("[00:01] 大家好 今天看外观"))
        assertTrue(result.contains("### [00:45] 续航实测"))
        assertTrue(result.contains("[00:50] 五小时续航开始"))
        assertTrue(result.contains("[01:30] 最终剩余百分之二十"))
    }

    @Test
    fun ranksPinnedAndUpCommentsBeforeGeneralAndFiltersNoise() {
        val comments = listOf(
            CommentItem(1, "路人甲", "", "哈哈哈", 9999, 0, 5, 0, isUp = false, isTop = false),
            CommentItem(2, "热心观众", "", "实测 04:12 那段功耗确实偏高一点", 500, 0, 6, 0, isUp = false, isTop = false),
            CommentItem(3, "极客测试君", "", "勘误：视频 03:20 处价格应该是 2999 不是 2899", 10, 0, 6, 0, isUp = true, isTop = false),
            CommentItem(4, "置顶课代表", "", "一图流省流：买前先看 05:00", 80, 0, 6, 0, isUp = false, isTop = true),
        )
        val ranked = extractTopCommentsForAi(comments, maxCount = 3)
        assertEquals(listOf(4L, 3L, 2L), ranked.map { it.rpid })
    }

    @Test
    fun extractsDanmakuPeaksWithoutLowInfoFlood() {
        val danmaku = listOf(
            DanmakuItem(62_000L, 1, 0, 25f, "哈哈哈"),
            DanmakuItem(63_000L, 1, 0, 25f, "666"),
            DanmakuItem(64_000L, 1, 0, 25f, "这里参数其实算错了"),
            DanmakuItem(65_000L, 1, 0, 25f, "注意右上角功耗读数"),
            DanmakuItem(10_000L, 1, 0, 25f, "只有一条不触发峰值"),
        )
        val peaks = extractDanmakuPeaks(danmaku, bucketSec = 15, maxPeaks = 3)
        assertEquals(1, peaks.size)
        assertEquals(60_000L, peaks[0].timestampMs)
        assertTrue(peaks[0].samples.contains("这里参数其实算错了"))
        assertFalse(peaks[0].samples.any { it.contains("哈哈") })
    }

    @Test
    fun truncatesPlainTextAroundPlaybackProgressWhileKeepingFullMarkdown() {
        val longCues = (0 until 120).map { idx ->
            SubtitleCue(
                fromMs = idx * 10_000L,
                toMs = idx * 10_000L + 5_000L,
                text = "第${idx}段测试内容：续航曲线与能效表现分析_${"x".repeat(40)}",
            )
        }
        val bundle = buildVideoAiContext(
            input = VideoAiContextInput(
                detail = sampleDetail(),
                currentCid = 2002L,
                positionMs = 600_000L,
                tags = listOf(VideoTag(1, "HyperOS", ""), VideoTag(2, "测试曲", "bgm")),
                subtitles = longCues,
                subtitleLanguage = "中文（自动）",
            ),
            options = VideoAiContextOptions(maxChars = 2_400),
        )
        assertTrue(bundle.truncated)
        assertTrue(bundle.plainText.length <= 2_600)
        assertTrue(bundle.plainText.contains("当前观看进度**：10:00"))
        assertTrue(bundle.plainText.contains("第60段测试内容"))
        assertTrue(bundle.markdown.contains("第119段测试内容"))
        assertEquals("BV1test12345_ai_context.md", bundle.fileName)
    }

    @Test
    fun handlesNoSubtitleFallbackAndEscapesAssistJsonLd() {
        val summary = VideoAiSummary(
            summary = "核心总结：\"续航稳\"",
            sections = listOf(VideoAiSummarySection("实测结论", 320L)),
            available = true,
        )
        val bundle = buildVideoAiContext(
            VideoAiContextInput(detail = sampleDetail(), currentCid = 2002L, aiSummary = summary),
        )
        assertFalse(bundle.truncated)
        assertTrue(bundle.markdown.contains("当前视频暂无可用字幕"))
        assertTrue(bundle.markdown.contains("[05:20] **实测结论**"))

        val json = buildVideoAssistStructuredData(sampleDetail(), 95_000L, aiSummary = summary)
        assertTrue(json.contains("""\"全解析\""""))
        assertTrue(json.contains(""""startOffset":95"""))
        assertTrue(json.contains("https://www.bilibili.com/video/BV1test12345"))
        assertTrue(json.length <= 3_500)
    }
}
