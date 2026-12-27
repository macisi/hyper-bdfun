package com.aritxonly.bdfun.di

import com.aritxonly.bdfun.core.application.SessionIdentity
import com.aritxonly.bdfun.core.domain.VideoMetadataRepository
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test
import java.lang.reflect.Proxy

class LiveDanmakuRulesCacheTest {
    @Test fun isolatesRulesHolderBySessionIdentity() {
        val repo = Proxy.newProxyInstance(
            VideoMetadataRepository::class.java.classLoader,
            arrayOf(VideoMetadataRepository::class.java),
        ) { _, _, _ -> null } as VideoMetadataRepository
        val cache = LiveDanmakuRulesCache(repo)
        val first = cache.current(SessionIdentity(mid = 100L, revision = 1))
        val same = cache.current(SessionIdentity(mid = 100L, revision = 1))
        val switchedAccount = cache.current(SessionIdentity(mid = 200L, revision = 1))
        val refreshedSession = cache.current(SessionIdentity(mid = 200L, revision = 2))
        assertSame(first, same)
        assertNotSame(first, switchedAccount)
        assertNotSame(switchedAccount, refreshedSession)
    }
}
