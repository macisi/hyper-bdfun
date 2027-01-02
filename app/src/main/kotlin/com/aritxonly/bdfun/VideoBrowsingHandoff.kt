package com.aritxonly.bdfun

import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.Bundle
import com.aritxonly.bdfun.feature.video.application.RetainedVideoParentPort
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingState
import com.aritxonly.bdfun.navigation.createRouteIntent
import com.aritxonly.bdfun.navigation.videoRoute
import java.lang.ref.WeakReference

internal class VideoBrowsingHandoff private constructor(
    private var payload: Payload?,
) : Binder() {
    class Payload(val snapshot: VideoBrowsingState, val transitionParent: WeakReference<VideoActivity>?) {
        fun toRetainedParent(child: VideoActivity): RetainedVideoParentPort? =
            transitionParent?.get()
                ?.takeUnless { it.isFinishing || it.isDestroyed }
                ?.let { AndroidRetainedVideoParent(WeakReference(child), it) }
    }

    companion object {
        private const val EXTRA_HANDOFF = "com.aritxonly.bdfun.BROWSING_HANDOFF"
        private const val STATE = "state"

        fun createIntent(
            source: Context,
            snapshot: VideoBrowsingState,
            transitionParent: VideoActivity? = null,
        ): Intent {
            val currentVideo = snapshot.current?.video
            val seasonId = if (snapshot.backStack.size <= 1) snapshot.rootSeasonId else 0L
            val destination = if (currentVideo != null) {
                createRouteIntent(
                    source,
                    videoRoute(
                        currentVideo.withKnownVideoDimension(),
                        openedFromPlayer = snapshot.rootOpenedFromPlayer,
                        seasonId = seasonId,
                    ),
                )
            } else {
                Intent(source, VideoActivity::class.java)
            }
            return destination.apply {
                attach(this, snapshot, transitionParent)
            }
        }

        fun attach(intent: Intent, snapshot: VideoBrowsingState, transitionParent: VideoActivity? = null) {
            val payload = Payload(snapshot, transitionParent?.let { WeakReference(it) })
            intent.putExtra(EXTRA_HANDOFF, Bundle().apply { putBinder(STATE, VideoBrowsingHandoff(payload)) })
        }

        fun consume(intent: Intent): Payload? {
            val handoff = intent.getBundleExtra(EXTRA_HANDOFF)?.getBinder(STATE) as? VideoBrowsingHandoff
                ?: return null
            intent.removeExtra(EXTRA_HANDOFF)
            return handoff.payload.also { handoff.payload = null }
        }
    }
}
