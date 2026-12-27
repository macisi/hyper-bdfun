package com.aritxonly.bdfun.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoViewerGeometryTest {

    private val screenW = 1080f
    private val screenH = 2400f

    /** 4:3 横图：全屏 Contain 后宽 1080、高 810，上下各留 795。 */
    private val landscape = 4f / 3f

    private fun landscapeFrame(progress: Float) = photoMorphFrame(
        progress = progress,
        originX = 100f,
        originY = 200f,
        originWidth = 540f,
        originHeight = 300f,
        screenWidth = screenW,
        screenHeight = screenH,
        imageAspect = landscape,
        originRadius = 30f,
    )

    @Test fun zeroProgressSitsOnThumbnailRect() {
        val f = landscapeFrame(0f)
        // 裁剪框与卡片完全重合
        assertEquals(100f, f.clipLeft, 0.001f)
        assertEquals(200f, f.clipTop, 0.001f)
        assertEquals(540f, f.clipWidth, 0.001f)
        assertEquals(300f, f.clipHeight, 0.001f)
        // 图片要铺满这个框：按较长的一边算倍率（540/1080 = 300/810 = 0.5）
        assertEquals(0.5f, f.imageScale, 0.001f)
        assertEquals(370f, f.imageCenterX, 0.001f)
        assertEquals(350f, f.imageCenterY, 0.001f)
        assertEquals(30f, f.cornerRadius, 0.001f)
    }

    @Test fun fullProgressShowsWholeImage() {
        val f = landscapeFrame(1f)
        // 裁剪框就是图片在全屏里 Contain 后的矩形
        assertEquals(0f, f.clipLeft, 0.001f)
        assertEquals(795f, f.clipTop, 0.001f)
        assertEquals(1080f, f.clipWidth, 0.001f)
        assertEquals(810f, f.clipHeight, 0.001f)
        // 倍率为 1，不裁切、不变形
        assertEquals(1f, f.imageScale, 0.001f)
        assertEquals(540f, f.imageCenterX, 0.001f)
        assertEquals(1200f, f.imageCenterY, 0.001f)
        assertEquals(0f, f.cornerRadius, 0.001f)
    }

    @Test fun middleFrameStaysProportional() {
        val f = landscapeFrame(0.5f)
        // 图片本身的尺寸不随进度变化，只有倍率变化——所以等比，永远不会被压扁
        assertEquals(1080f, f.imageWidth, 0.001f)
        assertEquals(810f, f.imageHeight, 0.001f)
        assertEquals(0.75f, f.imageScale, 0.001f)
        assertEquals(50f, f.clipLeft, 0.001f)
        assertEquals(497.5f, f.clipTop, 0.001f)
        assertEquals(810f, f.clipWidth, 0.001f)
        assertEquals(555f, f.clipHeight, 0.001f)
        assertEquals(15f, f.cornerRadius, 0.001f)
    }

    @Test fun portraitImageUsesWidthWhenTall() {
        // 9:16 竖图比屏幕更窄：宽度撑满 1080，高度按比例到 1920
        val f = photoMorphFrame(
            progress = 1f,
            originX = 0f, originY = 0f, originWidth = 540f, originHeight = 960f,
            screenWidth = screenW, screenHeight = screenH,
            imageAspect = 9f / 16f,
            originRadius = 0f,
        )
        assertEquals(1080f, f.clipWidth, 0.01f)
        assertEquals(1920f, f.clipHeight, 0.01f)
        assertEquals(0f, f.clipLeft, 0.01f)
        assertEquals(240f, f.clipTop, 0.01f)
    }

    @Test fun progressIsClamped() {
        assertEquals(landscapeFrame(0f), landscapeFrame(-1f))
        assertEquals(landscapeFrame(1f), landscapeFrame(2f))
    }

    @Test fun dismissProgressUsesHalfScreen() {
        assertEquals(0f, photoDismissProgress(0f, screenH), 0.0001f)
        assertEquals(0.5f, photoDismissProgress(screenH / 4f, screenH), 0.0001f)
        assertEquals(1f, photoDismissProgress(screenH, screenH), 0.0001f)
        assertEquals(0.5f, photoDismissProgress(-screenH / 4f, screenH), 0.0001f)
        assertEquals(0f, photoDismissProgress(100f, 0f), 0.0001f)
    }

    @Test fun backdropZoomsInOnOpenAndReturnsOnDrag() {
        assertEquals(1f, photoBackdropScaleAt(0f, 0f), 0.0001f)
        assertEquals(1f + PhotoViewerBackdropZoomIn, photoBackdropScaleAt(1f, 0f), 0.0001f)
        assertEquals(1.05f, photoBackdropScaleAt(1f, 0.5f), 0.0001f)
        assertEquals(1f, photoBackdropScaleAt(1f, 1f), 0.0001f)
    }

    @Test fun backdropNeverShrinksBelowNormal() {
        // 松手退出时 dragY 是冻结的，进度还在往 0 走；底层只能回到 1.0，不能缩到 0.9。
        for (p in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
            for (d in listOf(0f, 0.4f, 0.8f, 1f)) {
                assertTrue("p=$p d=$d", photoBackdropScaleAt(p, d) >= 1f - 0.0001f)
            }
        }
        assertEquals(1f, photoBackdropScaleAt(0f, 1f), 0.0001f)
        assertEquals(1.1f, photoBackdropScaleAt(1f, 0f), 0.0001f)
    }

    @Test fun dismissalNeedsDistanceOrSpeed() {
        assertFalse(photoShouldDismiss(dismissProgress = 0.1f, velocityY = 100f))
        assertTrue(photoShouldDismiss(dismissProgress = 0.2f, velocityY = 0f))
        assertTrue(photoShouldDismiss(dismissProgress = 0.01f, velocityY = 1000f))
        assertTrue(photoShouldDismiss(dismissProgress = 0.01f, velocityY = -1000f))
    }

    @Test fun morphProgressTracksMidOpenWithoutMutatingComposeProgress() {
        val state = PhotoViewerTransitionState()
        assertEquals(0f, state.progress.floatValue, 0.0001f)
        assertFalse(state.morphDrawn)

        state.onMorphProgress(0.45f)

        assertTrue(state.morphDrawn)
        assertEquals(0.45f, state.morphProgress, 0.0001f)
        // 逐帧形变期间不写 Compose Snapshot，避免每帧唤醒 Recomposer 导致掉帧。
        assertEquals(0f, state.progress.floatValue, 0.0001f)
        // 中途打断关闭应从当前实时进度衔接退场。
        assertEquals(0.45f, state.morphStartFrom(open = false), 0.0001f)
        assertEquals(0f, state.morphStartFrom(open = true), 0.0001f)
    }

    @Test fun resetTransientClearsChromeAndMorphFlags() {
        val state = PhotoViewerTransitionState().apply {
            dragY = 120f
            backProgress = 0.3f
            zoom = 2.5f
            menuVisible = true
            rotationQuarter = 2
            closing = true
            morphDrawn = true
            chromeReady = true
            footerExpandedOnOpen = false
        }

        state.resetTransient()

        assertEquals(0f, state.dragY, 0.0001f)
        assertEquals(0f, state.backProgress, 0.0001f)
        assertEquals(1f, state.zoom, 0.0001f)
        assertFalse(state.informationVisible)
        assertFalse(state.menuVisible)
        assertEquals(0, state.rotationQuarter)
        assertFalse(state.closing)
        assertFalse(state.morphDrawn)
        assertFalse(state.chromeReady)
    }

    @Test fun clippedOriginKeepsUnclippedImageScaleAndInterpolatesClipRect() {
        val origin = PhotoMorphRect(52f, 318f, 758f, 1573f)
        val visible = PhotoMorphRect(52f, 390f, 758f, 1573f)
        val screenWidth = 1280f
        val screenHeight = 2772f
        val aspect = 1080f / 2400f

        val unclippedStart = photoMorphFrame(
            progress = 0f,
            origin = origin,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            imageAspect = aspect,
            originRadius = 26f,
        )
        val clippedStart = photoMorphFrame(
            progress = 0f,
            origin = origin,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            imageAspect = aspect,
            originRadius = 26f,
            visibleClip = visible,
        )
        // 可见裁剪框裁掉顶部 72px，但图片缩放与中心严格锁在未裁剪图框上，避免首帧比例跳变。
        assertEquals(390f, clippedStart.clipTop, 0.001f)
        assertEquals(1183f, clippedStart.clipHeight, 0.001f)
        assertEquals(52f, clippedStart.clipLeft, 0.001f)
        assertEquals(706f, clippedStart.clipWidth, 0.001f)
        assertEquals((318f + 1573f) / 2f, clippedStart.imageCenterY, 0.001f)
        assertEquals(unclippedStart.imageScale, clippedStart.imageScale, 0.0001f)
        assertEquals(unclippedStart.imageCenterX, clippedStart.imageCenterX, 0.001f)
        assertEquals(unclippedStart.imageCenterY, clippedStart.imageCenterY, 0.001f)

        val end = photoMorphFrame(
            progress = 1f,
            origin = origin,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            imageAspect = aspect,
            originRadius = 26f,
            visibleClip = visible,
        )
        val mid = photoMorphFrame(
            progress = 0.5f,
            origin = origin,
            screenWidth = screenWidth,
            screenHeight = screenHeight,
            imageAspect = aspect,
            originRadius = 26f,
            visibleClip = visible,
        )
        assertEquals((clippedStart.clipTop + end.clipTop) / 2f, mid.clipTop, 0.001f)
        assertEquals((clippedStart.clipHeight + end.clipHeight) / 2f, mid.clipHeight, 0.001f)
        assertEquals((clippedStart.imageCenterY + end.imageCenterY) / 2f, mid.imageCenterY, 0.001f)
        assertEquals((clippedStart.imageScale + end.imageScale) / 2f, mid.imageScale, 0.0001f)
        assertEquals(1f, end.imageScale, 0.0001f)
        assertEquals(screenHeight, end.clipHeight, 0.01f)
        assertEquals(0f, end.clipTop, 0.01f)
    }

    @Test fun visibleClipMatchingOriginEqualsUnclippedOverload() {
        val origin = PhotoMorphRect(100f, 200f, 640f, 500f)
        for (p in listOf(0f, 0.5f, 1f)) {
            val legacy = photoMorphFrame(
                progress = p,
                originX = origin.left,
                originY = origin.top,
                originWidth = origin.width,
                originHeight = origin.height,
                screenWidth = screenW,
                screenHeight = screenH,
                imageAspect = landscape,
                originRadius = 30f,
            )
            val withClip = photoMorphFrame(
                progress = p,
                origin = origin,
                screenWidth = screenW,
                screenHeight = screenH,
                imageAspect = landscape,
                originRadius = 30f,
                visibleClip = origin,
            )
            assertEquals("p=$p", legacy, withClip)
        }
    }

    @Test fun originClipForPrefersPerPageClipAndFallsBackToOpeningClip() {
        val field = Class.forName("sun.misc.Unsafe").getDeclaredField("theUnsafe").apply { isAccessible = true }
        val unsafe = field.get(null)
        val alloc = unsafe.javaClass.getMethod("allocateInstance", Class::class.java)
        val source = alloc.invoke(unsafe, PhotoViewerSource::class.java) as PhotoViewerSource

        val openingClip = androidx.compose.ui.geometry.Rect(10f, 20f, 110f, 220f)
        val page0Clip = androidx.compose.ui.geometry.Rect(1f, 2f, 3f, 4f)
        val page1Clip = androidx.compose.ui.geometry.Rect(5f, 6f, 7f, 8f)

        val requestWithPerPage = PhotoViewerRequest(
            source = source,
            images = listOf("a", "b", "c"),
            index = 1,
            originClip = openingClip,
            originClips = listOf(page0Clip, page1Clip, null),
        )
        assertEquals(page0Clip, requestWithPerPage.originClipFor(0))
        assertEquals(page1Clip, requestWithPerPage.originClipFor(1))
        assertEquals(null, requestWithPerPage.originClipFor(2))

        val requestFallback = PhotoViewerRequest(
            source = source,
            images = listOf("a", "b"),
            index = 1,
            originClip = openingClip,
            originClips = listOf(null, null),
        )
        assertEquals(null, requestFallback.originClipFor(0))
        assertEquals(openingClip, requestFallback.originClipFor(1))
    }

    @Test fun predictiveBackDimsPartiallyWithoutReplacingVerticalDrag() {
        val state = PhotoViewerTransitionState().apply {
            size = androidx.compose.ui.unit.IntSize(1080, 2400)
        }
        state.backProgress = 1f
        assertEquals(0.45f, state.dismissProgress, 0.0001f)

        state.backProgress = 0.5f
        assertEquals(0.225f, state.dismissProgress, 0.0001f)

        state.dragY = 600f // 0.5 of half-screen (1200)
        assertEquals(0.5f, state.dismissProgress, 0.0001f)
    }
}
