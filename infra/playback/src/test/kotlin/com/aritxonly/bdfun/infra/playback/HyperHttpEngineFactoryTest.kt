@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.aritxonly.bdfun.infra.playback

import android.content.Context
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
class HyperHttpEngineFactoryTest {
    private object NoopTransferListener : TransferListener {
        override fun onTransferInitializing(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onTransferStart(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
        override fun onBytesTransferred(
            source: DataSource,
            dataSpec: DataSpec,
            isNetwork: Boolean,
            bytesTransferred: Int,
        ) = Unit
        override fun onTransferEnd(source: DataSource, dataSpec: DataSpec, isNetwork: Boolean) = Unit
    }

    @Test
    fun sdk33FallsBackToDefaultHttpDataSourceAndReportsSummary() {
        val context = RuntimeEnvironment.getApplication()
        val factory = HyperHttpEngineFactory.createFactory(
            context = context,
            userAgent = "bdFunTest/1.0",
            headers = mapOf("Referer" to "https://www.bilibili.com/"),
            connectTimeoutMs = 4_000,
            readTimeoutMs = 8_000,
            allowCrossProtocolRedirects = true,
            transferListener = NoopTransferListener,
        )
        assertTrue(factory is DefaultHttpDataSource.Factory)
        assertNotNull(factory.createDataSource())

        val summary = HyperHttpEngineFactory.transportSummary(context)
        assertTrue(summary.contains("DefaultHttpDataSource"))
        assertTrue(summary.contains("SDK 33"))
    }

    @Test
    fun sdkAndExtensionGateHandlesApi34AndSExtension7Safely() {
        assertFalse(HyperHttpEngineFactory.isHttpEngineSupported(sdkInt = 30, sExtensionVersion = { 99 }))
        assertFalse(HyperHttpEngineFactory.isHttpEngineSupported(sdkInt = 33, sExtensionVersion = { 6 }))
        assertTrue(HyperHttpEngineFactory.isHttpEngineSupported(sdkInt = 33, sExtensionVersion = { 7 }))
        assertFalse(
            HyperHttpEngineFactory.isHttpEngineSupported(
                sdkInt = 33,
                sExtensionVersion = { error("SdkExtensions unavailable") },
            ),
        )
        assertTrue(HyperHttpEngineFactory.isHttpEngineSupported(sdkInt = 34, sExtensionVersion = { 0 }))
        assertTrue(HyperHttpEngineFactory.isHttpEngineSupported(sdkInt = 37, sExtensionVersion = { 0 }))
    }

    @Test
    fun engineBridgeForwardsParametersAndFallsBackOnInitFailure() {
        val context = RuntimeEnvironment.getApplication()
        val delegateFactory = DefaultHttpDataSource.Factory()
        val calls = AtomicInteger(0)
        var capturedUa = ""
        var capturedHeaders: Map<String, String> = emptyMap()
        var capturedConnectTimeout = 0
        var capturedReadTimeout = 0
        var capturedRedirects = false
        var capturedListener: TransferListener? = null

        val fakeBridge = object : HyperHttpEngineFactory.EngineBridge {
            override fun createDataSourceFactory(
                appContext: Context,
                executor: Executor,
                userAgent: String,
                headers: Map<String, String>,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
                allowCrossProtocolRedirects: Boolean,
                transferListener: TransferListener?,
            ): HttpDataSource.Factory {
                calls.incrementAndGet()
                capturedUa = userAgent
                capturedHeaders = headers
                capturedConnectTimeout = connectTimeoutMs
                capturedReadTimeout = readTimeoutMs
                capturedRedirects = allowCrossProtocolRedirects
                capturedListener = transferListener
                return delegateFactory
            }

            override fun engineVersion(appContext: Context): String = "HttpEngine/133.0.6943"
        }

        val headers = mapOf("Referer" to "https://live.bilibili.com/", "Origin" to "https://live.bilibili.com")
        val built = HyperHttpEngineFactory.createFactoryInternal(
            context = context,
            userAgent = "HyperUA/4.0",
            headers = headers,
            connectTimeoutMs = 6_000,
            readTimeoutMs = 12_000,
            allowCrossProtocolRedirects = true,
            transferListener = NoopTransferListener,
            sdkInt = 37,
            bridgeProvider = { fakeBridge },
        )
        assertSame(delegateFactory, built)
        assertEquals(1, calls.get())
        assertEquals("HyperUA/4.0", capturedUa)
        assertEquals(headers, capturedHeaders)
        assertEquals(6_000, capturedConnectTimeout)
        assertEquals(12_000, capturedReadTimeout)
        assertTrue(capturedRedirects)
        assertSame(NoopTransferListener, capturedListener)

        val activeSummary = HyperHttpEngineFactory.transportSummaryInternal(
            context = context,
            sdkInt = 37,
            bridgeProvider = { fakeBridge },
        )
        assertEquals(
            "HttpEngine (HTTP/3 QUIC + HTTP/2 + Brotli · HttpEngine/133.0.6943)",
            activeSummary,
        )

        val brokenBridge = object : HyperHttpEngineFactory.EngineBridge {
            override fun createDataSourceFactory(
                appContext: Context,
                executor: Executor,
                userAgent: String,
                headers: Map<String, String>,
                connectTimeoutMs: Int,
                readTimeoutMs: Int,
                allowCrossProtocolRedirects: Boolean,
                transferListener: TransferListener?,
            ): HttpDataSource.Factory = throw LinkageError("Simulated missing native cronet")

            override fun engineVersion(appContext: Context): String = throw IllegalStateException("Engine disabled")
        }

        val fallback = HyperHttpEngineFactory.createFactoryInternal(
            context = context,
            userAgent = "HyperUA/4.0",
            headers = headers,
            sdkInt = 37,
            bridgeProvider = { brokenBridge },
        )
        assertTrue(fallback is DefaultHttpDataSource.Factory)
        val fallbackSummary = HyperHttpEngineFactory.transportSummaryInternal(
            context = context,
            sdkInt = 37,
            bridgeProvider = { brokenBridge },
        )
        assertTrue(fallbackSummary.contains("DefaultHttpDataSource"))
    }
}
