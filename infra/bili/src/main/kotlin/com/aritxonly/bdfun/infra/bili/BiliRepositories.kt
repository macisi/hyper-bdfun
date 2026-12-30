package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.common.AppError
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.domain.*
import kotlinx.coroutines.CancellationException
import java.io.IOException

internal class BiliVideoRepository(private val api: BiliApiContext) : VideoRepository {
    override suspend fun videoDetail(bvid: String) = biliOutcome { api.view(bvid) }
    override suspend fun related(bvid: String) = biliOutcome { api.related(bvid) }
    override suspend fun pgcEpisode(epId: Long, seasonId: Long) = biliOutcome { api.pgcVideoDetail(epId, seasonId) }
}

internal class BiliPortraitFeedRepository(private val api: BiliApiContext) : PortraitFeedRepository {
    override suspend fun load(cursor: Long) =
        loadPage(cursor, 1, java.util.UUID.randomUUID().toString(), 0L)

    override suspend fun loadPage(cursor: Long, page: Int, sessionId: String, seedAid: Long) = biliOutcome {
        api.portraitBatch(cursor, page, sessionId, seedAid)
    }

    override suspend fun fallback(page: Int) = biliOutcome {
        api.recommend(page, web = false)
    }
}

internal class BiliFeedRepository(
    private val api: BiliApiContext,
    private val web: () -> Boolean = { false },
) : FeedRepository {
    override suspend fun recommend(page: Int) =
        biliOutcome { api.recommend(freshIndex = page, web = web(), isRefresh = false) }
    override suspend fun recommendRefresh(batch: Int) =
        biliOutcome { api.recommend(freshIndex = batch, web = web(), isRefresh = true) }
    override suspend fun dynamics(offset: String) =
        biliOutcome { api.dynamicPage("all", offset) }
}

internal class BiliAccountRepository(private val api: BiliApiContext) : AccountRepository {
    override suspend fun profile() = biliOutcome { api.nav() }
    override suspend fun generateQr() = biliOutcome { api.qrGenerate() }
    override suspend fun pollQr(key: String) = biliOutcome { api.qrPoll(key) }
    override fun logout() = api.logout()
}

internal class BiliDynamicBadgeRepository(private val api: BiliApiContext) : DynamicBadgeRepository {
    override suspend fun redCount() = biliOutcome { api.dynamicRedCount() }
    override suspend fun updateBaseline() = biliOutcome { api.dynamicUpdateBaseline() }
    override suspend fun updateCount(baseline: String) = biliOutcome { api.dynamicUpdateCount(baseline) }
}

internal enum class BiliErrorPolicy { Structured, RawMessage }

internal suspend fun <T> biliOutcome(
    policy: BiliErrorPolicy = BiliErrorPolicy.Structured,
    fallback: String = "",
    block: suspend () -> T,
): Outcome<T> = try {
    Outcome.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: BiliException) {
    val message = e.message
    val error = when {
        policy == BiliErrorPolicy.RawMessage -> AppError.Unknown(message)
        e.code == -101 -> AppError.LoginExpired
        e.code == -352 || e.code == -412 -> AppError.RiskControl(message)
        message == "数据解析失败" || message == "服务器返回为空" -> AppError.Parsing(message)
        e.code == -1 || e.code in 400..599 -> AppError.Network(message)
        else -> AppError.Unknown(message)
    }
    Outcome.Failure(error)
} catch (e: IOException) {
    val error = if (policy == BiliErrorPolicy.RawMessage) {
        AppError.Unknown(e.message ?: fallback)
    } else {
        AppError.Network(e.message.orEmpty())
    }
    Outcome.Failure(error)
} catch (e: Exception) {
    Outcome.Failure(
        AppError.Unknown(if (policy == BiliErrorPolicy.RawMessage) (e.message ?: fallback) else e.message.orEmpty()),
    )
}
