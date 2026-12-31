package com.aritxonly.bdfun.core.application

import com.aritxonly.bdfun.core.common.*
import com.aritxonly.bdfun.core.domain.AccountRepository
import com.aritxonly.bdfun.core.domain.SessionProfileCache
import com.aritxonly.bdfun.core.model.user.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SessionStateHolderTest {
    private fun user(mid: Long) = UserProfile(mid, "姓名", "", "", 1, 0.0, false, "")
    private class Fake : AccountRepository {
        var profile: Outcome<UserProfile?> = Outcome.Success(null)
        var gate: CompletableDeferred<Unit>? = null
        var logoutCount = 0
        override suspend fun profile(): Outcome<UserProfile?> { gate?.await(); return profile }
        override suspend fun generateQr(): Outcome<QrLogin> = error("unused")
        override suspend fun pollQr(key: String): Outcome<QrPoll> = error("unused")
        override fun logout() { logoutCount++ }
    }
    @Test fun initialResolutionSurvivesCancellationAndCompletesOnResponse() = runBlocking {
        val repository = Fake(); repository.gate = CompletableDeferred()
        val holder = SessionStateHolder(repository)
        assertFalse(holder.state.value.resolved)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.refresh() }
        assertFalse(holder.state.value.resolved)
        request.cancelAndJoin()
        assertFalse(holder.state.value.resolved)
        repository.gate!!.complete(Unit)
        holder.refresh()
        assertTrue(holder.state.value.resolved)
        assertNull(holder.currentUser)
    }
    @Test fun loginDuringOldRefreshCannotBeOverwritten() = runBlocking {
        val repository = Fake(); repository.gate = CompletableDeferred()
        val holder = SessionStateHolder(repository)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.refresh() }
        holder.update(user(2)); repository.gate!!.complete(Unit); request.join()
        assertEquals(2L, holder.currentUser?.mid)
        assertFalse(holder.state.value.refreshing)
    }
    @Test fun networkFailureKeepsSignedInUser() = runBlocking {
        val repository = Fake(); repository.profile = Outcome.Failure(AppError.Network("offline"))
        val holder = SessionStateHolder(repository); holder.update(user(1)); holder.refresh()
        assertEquals(1L, holder.currentUser?.mid)
        assertEquals(AppError.Network("offline"), holder.state.value.error)
    }
    @Test fun aTransientFailureDoesNotConfirmLoggedOutOnRestore() = runBlocking {
        val repository = Fake().apply { profile = Outcome.Failure(AppError.Network("offline")) }
        val holder = SessionStateHolder(repository)
        holder.refresh()
        assertFalse(holder.state.value.resolved)
        repository.profile = Outcome.Failure(AppError.LoginExpired)
        holder.refresh()
        assertTrue(holder.state.value.resolved)
    }
    @Test fun expiredLoginClearsUser() = runBlocking {
        val repository = Fake(); repository.profile = Outcome.Failure(AppError.LoginExpired)
        val holder = SessionStateHolder(repository); holder.update(user(1)); holder.refresh()
        assertNull(holder.currentUser)
    }
    @Test fun logoutInvalidatesInFlightRefreshAndClearsCookiesThroughRepository() = runBlocking {
        val repository = Fake(); repository.profile = Outcome.Success(user(1)); repository.gate = CompletableDeferred()
        val holder = SessionStateHolder(repository); holder.update(user(1))
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.refresh() }
        holder.logout(); repository.gate!!.complete(Unit); request.join()
        assertNull(holder.currentUser); assertEquals(1, repository.logoutCount)
    }
    @Test fun cancelledRefreshUnlocksWithoutInventingError() = runBlocking {
        val repository = Fake(); repository.gate = CompletableDeferred()
        val holder = SessionStateHolder(repository)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.refresh() }
        request.cancelAndJoin()
        assertFalse(holder.state.value.refreshing); assertNull(holder.state.value.error)
    }

    @Test fun refreshIdentityChangesAdvanceRevisionAndReleaseBusy() = runBlocking {
        val repository = Fake(); val holder = SessionStateHolder(repository)
        repository.profile = Outcome.Success(user(1)); holder.refresh()
        val first = holder.state.value.revision
        assertEquals(1L, first); assertFalse(holder.state.value.refreshing)
        repository.profile = Outcome.Success(user(2)); holder.refresh()
        repository.profile = Outcome.Success(user(1)); holder.refresh()
        assertEquals(first + 2, holder.state.value.revision)
        assertFalse(holder.state.value.refreshing)
    }
    @Test fun expiredOrNullProfileInvalidatesIdentityOnlyOnce() = runBlocking {
        val repository = Fake(); val holder = SessionStateHolder(repository); holder.update(user(1))
        val initial = holder.state.value.revision
        repository.profile = Outcome.Failure(AppError.LoginExpired); holder.refresh()
        assertEquals(initial + 1, holder.state.value.revision); assertFalse(holder.state.value.refreshing)
        holder.refresh(); assertEquals(initial + 1, holder.state.value.revision)
        holder.update(user(1)); val signed = holder.state.value.revision
        repository.profile = Outcome.Success(null); holder.refresh()
        assertEquals(signed + 1, holder.state.value.revision); assertNull(holder.currentUser)
        assertFalse(holder.state.value.refreshing)
    }
    @Test fun sameAccountProfileRefreshAndTransientErrorsKeepRevision() = runBlocking {
        val repository = Fake(); val holder = SessionStateHolder(repository); holder.update(user(1))
        val initial = holder.state.value.revision
        repository.profile = Outcome.Success(user(1).copy(name = "updated")); holder.refresh()
        assertEquals(initial, holder.state.value.revision); assertEquals("updated", holder.currentUser?.name)
        repository.profile = Outcome.Failure(AppError.Network("offline")); holder.refresh()
        assertEquals(initial, holder.state.value.revision); assertFalse(holder.state.value.refreshing)
    }

    private class FakeCache(initial: UserProfile? = null) : SessionProfileCache {
        var value: UserProfile? = initial
        var writeCount = 0
        override fun read(): UserProfile? = value
        override fun write(profile: UserProfile?) {
            value = profile
            writeCount++
        }
    }
    @Test fun hydratedInitialUserVerifiesSilentlyAndKeepsCacheOnNetworkError() = runBlocking {
        val repository = Fake(); val cached = user(1).copy(name = "旧缓存")
        val cache = FakeCache(cached)
        val holder = SessionStateHolder(repository, cache, cached)
        assertEquals(1L, holder.currentUser?.mid)
        assertFalse(holder.state.value.resolved)

        repository.profile = Outcome.Failure(AppError.Network("offline"))
        holder.refresh()
        assertEquals(1L, holder.currentUser?.mid)
        assertEquals(0L, holder.state.value.revision)
        assertEquals(0, cache.writeCount)

        repository.profile = Outcome.Success(user(1).copy(name = "最新资料"))
        holder.refresh()
        assertTrue(holder.state.value.resolved)
        assertEquals(0L, holder.state.value.revision)
        assertEquals("最新资料", holder.currentUser?.name)
        assertEquals("最新资料", cache.value?.name)
        assertEquals(1, cache.writeCount)
    }
    @Test fun refreshExpiredOrNullClearsHydratedUserAndCache() = runBlocking {
        val repository = Fake(); val cache = FakeCache(user(1))
        val holder = SessionStateHolder(repository, cache, user(1))
        repository.profile = Outcome.Failure(AppError.LoginExpired)
        holder.refresh()
        assertNull(holder.currentUser)
        assertNull(cache.value)
        assertTrue(holder.state.value.resolved)

        val holder2 = SessionStateHolder(repository, cache, user(2))
        cache.write(user(2))
        repository.profile = Outcome.Success(null)
        holder2.refresh()
        assertNull(holder2.currentUser)
        assertNull(cache.value)
    }
    @Test fun updateAndStaleRefreshRespectProfileCacheOwnership() = runBlocking {
        val repository = Fake().apply {
            profile = Outcome.Success(user(1))
            gate = CompletableDeferred()
        }
        val cache = FakeCache()
        val holder = SessionStateHolder(repository, cache)
        val request = launch(start = CoroutineStart.UNDISPATCHED) { holder.refresh() }
        holder.update(user(2))
        assertEquals(2L, cache.value?.mid)
        repository.gate!!.complete(Unit)
        request.join()
        assertEquals(2L, holder.currentUser?.mid)
        assertEquals(2L, cache.value?.mid)
        holder.logout()
        assertNull(cache.value)
    }
    @Test fun restoreCachedSessionProfileValidatesLoginAndCookieMid() {
        val cache = FakeCache(user(100))
        assertEquals(100L, restoreCachedSessionProfile(cache, isLoggedIn = true, cookieMid = 100L)?.mid)
        assertEquals(100L, restoreCachedSessionProfile(cache, isLoggedIn = true, cookieMid = 0L)?.mid)

        assertNull(restoreCachedSessionProfile(cache, isLoggedIn = true, cookieMid = 200L))
        assertNull(cache.value)

        cache.write(user(100))
        assertNull(restoreCachedSessionProfile(cache, isLoggedIn = false, cookieMid = 100L))
        assertNull(cache.value)

        cache.write(user(0))
        assertNull(restoreCachedSessionProfile(cache, isLoggedIn = true, cookieMid = 0L))
        assertNull(cache.value)
    }
    @Test fun resourceSlotUsesActualSessionRevisionAcrossConflatedIdentityChanges() = runBlocking {
        val repository = Fake(); val holder = SessionStateHolder(repository); holder.update(user(1))
        var released = 0
        val slot = SessionResourceSlot({ holder.identity }, { Any() }, { released++ })
        val original = slot.get()
        holder.update(user(2)); holder.update(user(1))
        val replacement = slot.get()
        assertNotSame(original, replacement); assertEquals(1, released)
        repository.profile = Outcome.Success(user(1).copy(name = "新资料")); holder.refresh()
        assertSame(replacement, slot.get())
        repository.profile = Outcome.Failure(AppError.LoginExpired); holder.refresh()
        assertNotSame(replacement, slot.get()); assertEquals(2, released)
        slot.close(); assertEquals(3, released)
    }
}
