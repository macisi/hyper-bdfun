package com.aritxonly.bdfun.infra.bili

import com.aritxonly.bdfun.core.domain.QrLoginRepository
import com.aritxonly.bdfun.core.domain.QrLoginResult
import kotlinx.coroutines.CancellationException

internal class BiliQrLoginRepository(private val api: BiliApiContext) : QrLoginRepository {
    override suspend fun generate() = qrResult { api.qrGenerate() }
    override suspend fun poll(key: String) = qrResult { api.qrPoll(key) }
}
private suspend fun <T> qrResult(block: suspend () -> T): QrLoginResult<T> = try {
    QrLoginResult.Success(block())
} catch (cancel: CancellationException) {
    throw cancel
} catch (failure: Exception) {
    QrLoginResult.Failure(failure.message)
}
