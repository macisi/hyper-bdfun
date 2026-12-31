package com.aritxonly.bdfun.feature.comment.application

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.comment.CommentPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommentSessionTest {

    @Test
    fun mainListStartPaginationAndSortClearLocalThreadProjection() = runBlocking {
        val env = CommentSessionTestEnv().apply {
            repo.pageHandler = { query, page ->
                when {
                    query.root > 0L -> Outcome.Success(
                        CommentPage(listOf(testCommentItem(20L, root = 10L, parent = 10L)), page, true, 1),
                    )
                    query.sortHot && page == 1 -> Outcome.Success(
                        CommentPage(listOf(testCommentItem(10L, replyCount = 1)), 1, isEnd = false, total = 2),
                    )
                    query.sortHot && page == 2 -> Outcome.Success(
                        CommentPage(listOf(testCommentItem(11L)), 2, isEnd = true, total = 2),
                    )
                    else -> Outcome.Success(
                        CommentPage(listOf(testCommentItem(12L)), 1, isEnd = true, total = 1),
                    )
                }
            }
        }
        val session = env.createSession(this)
        session.start()
        drainCoroutines()
        assertEquals(listOf(10L), session.state.value.main.items.map { it.rpid })
        assertTrue(session.shouldLoadMoreMain(0, 1))
        session.loadMoreMain()
        drainCoroutines()
        assertEquals(listOf(10L, 11L), session.state.value.main.items.map { it.rpid })

        session.openThread(testCommentItem(10L, replyCount = 1))
        drainCoroutines()
        assertTrue(
            session.submitReply(
                CommentSubmitRequest(text = "你好", targetRoot = 10L, targetParent = 10L),
            ),
        )
        drainCoroutines()
        assertEquals(1, session.state.value.thread.localCount)

        session.toggleMainSort()
        drainCoroutines()
        assertFalse(session.state.value.main.query.sortHot)
        assertEquals(listOf(12L), session.state.value.main.items.map { it.rpid })
        assertEquals(0, session.state.value.thread.localCount)
        session.close()
    }

    @Test
    fun submitReplyCoversRootPreviewAndNestedThreadMention() = runBlocking {
        val env = CommentSessionTestEnv(currentTimeMs = 12_000L).apply {
            repo.pageHandler = { query, page ->
                if (query.root == 10L) {
                    Outcome.Success(
                        CommentPage(
                            items = listOf(
                                testCommentItem(20L, root = 10L, parent = 10L),
                                testCommentItem(21L, root = 10L, parent = 10L),
                            ),
                            page = page,
                            isEnd = true,
                            total = 2,
                        ),
                    )
                } else {
                    Outcome.Success(
                        CommentPage(
                            items = listOf(testCommentItem(10L, replyCount = 2)),
                            page = page,
                            isEnd = true,
                            total = 1,
                        ),
                    )
                }
            }
            var nextId = 100L
            repo.postHandler = { Outcome.Success(++nextId) }
        }
        val effects = mutableListOf<CommentSessionEffect>()
        val session = env.createSession(this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        drainCoroutines()

        // 1) 一级评论：插入主表顶部、记录发送历史、发回滚顶部+Toast
        assertTrue(session.submitReply(CommentSubmitRequest(text = "沙发")))
        drainCoroutines()
        assertEquals(101L, session.state.value.main.items.first().rpid)
        assertEquals(listOf("沙发"), env.recordedHistory)
        assertTrue(effects.any { it == CommentSessionEffect.ScrollMainToHeaderAndFlash(101L) })

        // 2) 未开楼中楼直接回复主列表某人：挂入预览并闪烁主列表
        assertTrue(
            session.submitReply(
                CommentSubmitRequest(
                    text = "赞同",
                    targetName = "用户10",
                    targetMid = 1010L,
                    targetRoot = 10L,
                    targetParent = 10L,
                ),
            ),
        )
        drainCoroutines()
        assertTrue(effects.any { it == CommentSessionEffect.FlashMain(102L) })
        assertEquals(listOf(102L), session.state.value.main.items.first { it.rpid == 10L }.previewReplies.map { it.rpid })

        // 3) 展开楼中楼回复非楼主：拼接「回复 @路人甲 :」、过滤未保留 @、自动附加对方提及并插到 20L 下方
        session.openThread(session.state.value.main.items.first { it.rpid == 10L })
        drainCoroutines()
        assertTrue(
            session.submitReply(
                CommentSubmitRequest(
                    text = "对头 @保留",
                    selectedMentions = mapOf("保留" to 88L, "已删" to 99L),
                    targetName = "路人甲",
                    targetMid = 77L,
                    targetRoot = 10L,
                    targetParent = 20L,
                ),
            ),
        )
        drainCoroutines()
        val post = env.repo.sentPosts.last()
        assertEquals(" 回复 @路人甲 : 对头 @保留", post.text)
        assertEquals(mapOf("保留" to 88L, "路人甲" to 77L), post.atNameToMid)
        assertEquals(listOf(20L, 103L, 21L), session.state.value.thread.replies.map { it.rpid })
        assertEquals(103L, session.state.value.thread.latestLocalRpid)
        assertEquals(1L, session.state.value.thread.localRevision)
        assertEquals(" 回复 @路人甲 : 对头 @保留", session.state.value.thread.replies.first { it.rpid == 103L }.message)

        collectJob.cancel()
        session.close()
    }

    @Test
    fun deleteSyncsMainThreadAndFailurePreservesState() = runBlocking {
        val env = CommentSessionTestEnv().apply {
            val reply = testCommentItem(20L, root = 10L, parent = 10L)
            val root = testCommentItem(10L, replyCount = 1, previewReplies = listOf(reply))
            repo.pageHandler = { query, page ->
                if (query.root == 10L) Outcome.Success(CommentPage(listOf(reply), page, true, 1))
                else Outcome.Success(CommentPage(listOf(root), page, true, 1))
            }
            repo.deleteHandler = { _, rpid ->
                if (rpid == 999L) Outcome.Failure(AppError.Network("fail")) else Outcome.Success(Unit)
            }
        }
        val effects = mutableListOf<CommentSessionEffect>()
        val session = env.createSession(this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        drainCoroutines()
        val rootItem = session.state.value.main.items.single()
        session.openThread(rootItem)
        drainCoroutines()

        // 失败删除保持状态不变
        session.delete(testCommentItem(999L, root = 10L))
        drainCoroutines()
        assertTrue(effects.any { it == CommentSessionEffect.ShowToast("删除失败") })
        assertEquals(listOf(20L), session.state.value.thread.replies.map { it.rpid })

        // 删除回复：主表预览 + 楼中楼列表 + deleted 同步
        session.delete(testCommentItem(20L, root = 10L, parent = 10L))
        drainCoroutines()
        assertTrue(session.state.value.main.items.single().previewReplies.isEmpty())
        assertTrue(session.state.value.thread.replies.isEmpty())
        assertTrue(effects.any { it == CommentSessionEffect.BurstParticle(20L) })
        assertTrue(effects.any { it == CommentSessionEffect.ShowToast("已删除") })

        // 删除根评论：移出主表并收起对应楼中楼
        session.delete(rootItem)
        drainCoroutines()
        assertTrue(session.state.value.main.items.isEmpty())
        assertFalse(session.state.value.thread.visible)

        collectJob.cancel()
        session.close()
    }

    @Test
    fun actionsReportBlockLikeRollbackAndAccountInvalidation() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val env = CommentSessionTestEnv().apply {
            repo.pageHandler = { _, page ->
                Outcome.Success(CommentPage(listOf(testCommentItem(10L, like = 5)), page, true, 1))
            }
            repo.likeHandler = { _, _, _ -> gate.await(); Outcome.Success(Unit) }
        }
        val effects = mutableListOf<CommentSessionEffect>()
        val session = env.createSession(this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        drainCoroutines()
        val item = session.state.value.main.items.single()

        session.report(item)
        session.block(item)
        drainCoroutines()
        assertEquals(listOf(10L), env.repo.reportedRpids)
        assertEquals(listOf(item.mid), env.repo.blockedMids)
        assertTrue(effects.any { it == CommentSessionEffect.ShowToast("已举报") })
        assertTrue(effects.any { it == CommentSessionEffect.ShowToast("已加入黑名单") })

        // 进行中的点赞在账号失效/close 后必须回滚且不发射延迟响应
        session.toggleLike(item)
        drainCoroutines()
        assertEquals(6, env.likes.state.value[10L]?.count)

        val postGate = CompletableDeferred<Unit>()
        env.repo.postHandler = { postGate.await(); Outcome.Success(77L) }
        val latePost = async(start = CoroutineStart.UNDISPATCHED) {
            session.submitReply(CommentSubmitRequest("late"))
        }
        env.likes.clear()
        postGate.complete(Unit)
        assertFalse(latePost.await())
        assertFalse(session.isActive)

        session.close()
        gate.complete(Unit)
        drainCoroutines()
        assertNull(env.likes.state.value[10L])
        collectJob.cancel()
    }

    @Test
    fun focusCommentOpensThreadDirectlyAndFallsBackToFourMainPages() = runBlocking {
        // 路径 A：二级评论优先直接用 threadRoot 展开楼中楼
        val directEnv = CommentSessionTestEnv().apply {
            val root = testCommentItem(42L, replyCount = 1)
            val reply = testCommentItem(4201L, root = 42L, parent = 42L)
            repo.pageHandler = { query, page ->
                if (query.root == 42L) Outcome.Success(CommentPage(listOf(reply), page, true, 1, threadRoot = root))
                else Outcome.Success(CommentPage(emptyList(), page, true, 0))
            }
        }
        val directSession = directEnv.createSession(this)
        directSession.start()
        directSession.focusComment(rootRpid = 42L, targetRpid = 4201L)
        drainCoroutines()
        assertTrue(directSession.state.value.thread.visible)
        assertEquals(42L, directSession.state.value.thread.target?.rpid)
        assertEquals(4201L, directSession.state.value.thread.focusRpid)
        // 同 key 幂等消费，关闭后再调不会重开
        directSession.dismissThread()
        directSession.focusComment(rootRpid = 42L, targetRpid = 4201L)
        drainCoroutines()
        assertFalse(directSession.state.value.thread.visible)
        directSession.close()

        // 路径 B：一级评论最多连续翻到第 5 页（page in 1..4 继续 loadMore）定位并发出 ScrollMainToIndexAndFlash
        val fallbackEnv = CommentSessionTestEnv().apply {
            repo.pageHandler = { _, page ->
                val id = page * 10L
                Outcome.Success(CommentPage(listOf(testCommentItem(id)), page, isEnd = page >= 6, total = 6))
            }
        }
        val effects = mutableListOf<CommentSessionEffect>()
        val fallbackSession = fallbackEnv.createSession(this)
        val collectJob = launch { fallbackSession.effects.collect { effects += it } }
        fallbackSession.start()
        fallbackSession.focusComment(rootRpid = 30L, targetRpid = 0L)
        drainCoroutines()
        assertEquals(listOf(CommentSessionEffect.ScrollMainToIndexAndFlash(2, 30L)), effects)

        // 超过第 5 页（page == 5 时 5 !in 1..4）不再继续翻第 6 页，也不误发定位事件
        effects.clear()
        fallbackSession.focusComment(rootRpid = 60L, targetRpid = 0L)
        drainCoroutines()
        assertTrue(effects.none { it is CommentSessionEffect.ScrollMainToIndexAndFlash })
        assertTrue(fallbackEnv.repo.pageRequests.none { it.second >= 6 })

        collectJob.cancel()
        fallbackSession.close()
    }

    @Test
    fun fullscreenDismissesThreadKeepingTargetAndEmitsDismissMenu() = runBlocking {
        val env = CommentSessionTestEnv().apply {
            repo.pageHandler = { query, page ->
                if (query.root == 10L) Outcome.Success(CommentPage(emptyList(), page, true, 0))
                else Outcome.Success(CommentPage(listOf(testCommentItem(10L)), page, true, 1))
            }
        }
        val effects = mutableListOf<CommentSessionEffect>()
        val session = env.createSession(this)
        val collectJob = launch { session.effects.collect { effects += it } }
        session.start()
        drainCoroutines()

        val root = session.state.value.main.items.single()
        session.openThread(root, focusRpid = 20L)
        drainCoroutines()
        assertTrue(session.state.value.thread.visible)

        session.onFullscreenChanged(fullscreen = true)
        drainCoroutines()
        assertFalse(session.state.value.thread.visible)
        // 保留 target，退场弹簧才能完整播完
        assertEquals(10L, session.state.value.thread.target?.rpid)
        assertEquals(0L, session.state.value.thread.focusRpid)
        assertTrue(effects.any { it == CommentSessionEffect.DismissMenu })

        collectJob.cancel()
        session.close()
    }

    @Test
    fun submitReplyProjectsUploadedPicturesIntoLocalComment() = runBlocking {
        val env = CommentSessionTestEnv().apply {
            repo.pageHandler = { _, page -> Outcome.Success(CommentPage(emptyList(), page, true, 0)) }
            repo.postHandler = { Outcome.Success(88L) }
        }
        val session = env.createSession(this)
        session.start()
        drainCoroutines()

        val payload = """[{"img_src":"https://i0.hdslb.com/bfs/new_dyn/post.jpg","img_width":100,"img_height":80}]"""
        env.images.pictureUrlsHandler = { raw ->
            if (raw == payload) listOf("https://i0.hdslb.com/bfs/new_dyn/post.jpg") else emptyList()
        }
        val posted = session.submitReply(CommentSubmitRequest(text = "附图评论", pictures = payload))
        assertTrue(posted)
        drainCoroutines()

        val local = session.state.value.main.items.first { it.rpid == 88L }
        assertEquals(listOf("https://i0.hdslb.com/bfs/new_dyn/post.jpg"), local.pictures)
        session.close()
    }
}
