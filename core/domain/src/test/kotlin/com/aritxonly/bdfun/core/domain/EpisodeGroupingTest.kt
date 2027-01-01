package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.VideoEpisode
import com.aritxonly.bdfun.core.model.video.VideoEpisodeMeta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpisodeGroupingTest {
    private fun arcEpisode(index: Int, arc: String, epInArc: Int, section: String = "正片"): EpisodeCatalogItem =
        EpisodeCatalogItem(
            index = index,
            cid = 1000L + index,
            bvid = "BV$index",
            primaryLabel = "第 ${index + 1} 话",
            secondaryLabel = "$arc${epInArc.toString().padStart(2, '0')}",
            fullTitle = "第${index + 1}话 $arc$epInArc",
            duration = 1200,
            sectionTitle = section,
        )

    @Test fun arcClusteringGroupsNamedArcsAndSplitsReversed() {
        val items = buildList {
            for (i in 1..20) add(arcEpisode(size, "外海风云", i))
            for (i in 1..20) add(arcEpisode(size, "重返天南", i))
            for (i in 1..10) add(arcEpisode(size, "慕兰之战", i))
        }
        val ranges = buildEpisodeRanges(items, reversed = false)
        assertEquals(3, ranges.size)
        assertEquals("1-20: 外海风云", ranges[0].label)
        assertEquals(0..19, ranges[0].startOffset..ranges[0].endOffset)
        assertEquals("21-40: 重返天南", ranges[1].label)
        assertEquals("41-50: 慕兰之战", ranges[2].label)
        assertEquals(40..49, ranges[2].startOffset..ranges[2].endOffset)

        val reversed = buildEpisodeRanges(items, reversed = true)
        assertEquals("41-50: 慕兰之战", reversed[0].label)
        assertEquals(0..9, reversed[0].startOffset..reversed[0].endOffset)
        assertEquals("1-20: 外海风云", reversed[2].label)
        assertEquals(30..49, reversed[2].startOffset..reversed[2].endOffset)
    }

    @Test fun largeCatalogUsesFixedStepAndSmallCatalogOmitsRanges() {
        val small = (0 until 24).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        assertTrue(buildEpisodeRanges(small).isEmpty())

        val singleBucket25 = (0 until 25).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        assertTrue(buildEpisodeRanges(singleBucket25).isEmpty())

        val singleBucket30 = (0 until 30).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        assertTrue(buildEpisodeRanges(singleBucket30).isEmpty())

        val twoBuckets31 = (0 until 31).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        val twoRanges = buildEpisodeRanges(twoBuckets31)
        assertEquals(listOf("1-30", "31-31"), twoRanges.map { it.label })

        val large = (0 until 1050).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        val ranges = buildEpisodeRanges(large)
        assertEquals(21, ranges.size)
        assertEquals("1-50", ranges.first().label)
        assertEquals("1001-1050", ranges.last().label)
    }

    @Test fun partitionSectionsOrdersMainFirstAndResovesInitialSection() {
        val episodes = listOf(
            VideoEpisode("BV1", 1L, 11L, "花絮1", "", 100, meta = VideoEpisodeMeta(sectionTitle = "特别花絮", shortTitle = "花絮1")),
            VideoEpisode("BV2", 2L, 22L, "第1话", "", 1200, meta = VideoEpisodeMeta(sectionTitle = "正片", shortTitle = "第 1 话", longTitle = "初入修仙界")),
            VideoEpisode("BV3", 3L, 33L, "预告1", "", 60, meta = VideoEpisodeMeta(sectionTitle = "预告", shortTitle = "预告1", badge = "预告")),
        )
        val sections = partitionEpisodeSections(episodesToCatalogItems(episodes))
        assertEquals(listOf("正片", "特别花絮", "预告"), sections.map { it.title })
        assertEquals(2, resolveInitialSectionIndex(sections, currentCid = 33L))
        assertEquals(0, resolveInitialSectionIndex(sections, currentCid = 999L))
    }

    @Test fun defaultViewModeAndSearchFilterAdaptToCatalogShape() {
        val shortUgc = (0 until 10).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "P${it + 1}", "第${it + 1}节", "第${it + 1}节", 300)
        }
        assertEquals(EpisodeViewMode.CoverList, resolveDefaultEpisodeViewMode(isPgc = false, shortUgc))

        val numbered = (0 until 40).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "${it + 1}", "", "第${it + 1}话", 1200)
        }
        assertEquals(EpisodeViewMode.NumberGrid, resolveDefaultEpisodeViewMode(isPgc = true, numbered))

        val fanren = listOf(
            arcEpisode(0, "外海风云", 1),
            arcEpisode(1, "慕兰之战", 1),
            arcEpisode(2, "慕兰之战", 2),
        )
        assertEquals(EpisodeViewMode.CompactGrid, resolveDefaultEpisodeViewMode(isPgc = true, fanren))
        assertEquals(listOf(fanren[1], fanren[2]), filterEpisodeItems(fanren, "慕兰"))
        assertEquals(listOf(fanren[2]), filterEpisodeItems(fanren, "3"))
        assertEquals(listOf(fanren[0]), filterEpisodeItems(fanren, "外海"))
    }

    @Test fun resolveVisibleRangeHighlightsLastBucketAtBottomWithoutOverridingTop() {
        val large = (0 until 505).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        val ranges = buildEpisodeRanges(large)
        assertEquals(11, ranges.size)
        assertEquals("501-505", ranges.last().label)

        // 中段仍在翻页：保持按首项命中对应区间
        assertEquals(9, resolveVisibleRangeIndex(ranges, firstVisible = 488, lastVisible = 504, canScrollForward = true))
        // 触底时首项仍在 451-500 区间，末项已露出的最后一个 501-505 应点亮
        assertEquals(10, resolveVisibleRangeIndex(ranges, firstVisible = 488, lastVisible = 504, canScrollForward = false))
        // 全量内容一屏装下时首屏仍停在首个区间
        val compact = (0 until 31).map {
            EpisodeCatalogItem(it, it + 1L, "BV$it", "第 ${it + 1} 话", "", "第${it + 1}话", 600)
        }
        val compactRanges = buildEpisodeRanges(compact)
        assertEquals(0, resolveVisibleRangeIndex(compactRanges, firstVisible = 0, lastVisible = 30, canScrollForward = false))
        assertEquals(-1, resolveVisibleRangeIndex(emptyList(), firstVisible = 0, lastVisible = 0, canScrollForward = false))
    }

    @Test fun isEpisodeCatalogItemActiveMatchesCidOrBvidFallbackOnlyWhenNonEmpty() {
        val item = arcEpisode(0, "外海风云", 1)
        assertTrue(isEpisodeCatalogItemActive(item, currentCid = 1000L, currentBvid = "OTHER"))
        assertTrue(isEpisodeCatalogItemActive(item, currentCid = 0L, currentBvid = "BV0"))
        assertFalse(isEpisodeCatalogItemActive(item, currentCid = 0L, currentBvid = ""))
        assertFalse(isEpisodeCatalogItemActive(item, currentCid = 9999L, currentBvid = "BV9"))
        assertFalse(isEpisodeCatalogItemActive(item.copy(cid = 0L, bvid = ""), currentCid = 0L, currentBvid = ""))
    }
}
