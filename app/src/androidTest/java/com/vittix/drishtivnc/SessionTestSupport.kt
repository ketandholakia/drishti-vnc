package com.vittix.drishtivnc

import android.Manifest
import android.os.Build
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.rule.GrantPermissionRule
import com.vittix.drishtivnc.ui.RemoteSurfaceView

const val LOCAL_NETWORK_PERMISSION_SDK = 37

/**
 * Grants ACCESS_LOCAL_NETWORK on API 37+ (where apps targeting SDK 37 need it
 * to reach local addresses), and is a no-op on older releases.
 */
fun localNetworkPermissionRule(): GrantPermissionRule =
    if (Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK) {
        GrantPermissionRule.grant(Manifest.permission.ACCESS_LOCAL_NETWORK)
    } else {
        GrantPermissionRule.grant()
    }

/**
 * Polls for a test tag while manually advancing the paused Compose clock.
 * The connecting sheet shows an indeterminate progress animation, so tests
 * disable autoAdvance and drive frames by hand until the session is Running.
 */
fun waitForTagWithManualClock(rule: ComposeTestRule, tag: String, timeoutMs: Long) {
    rule.waitUntil(timeoutMs) {
        val present = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        if (!present) rule.mainClock.advanceTimeBy(50)
        present
    }
}

/** Finds the RemoteSurfaceView in an activity's view hierarchy (directly or inside Compose). */
fun findRemoteSurfaceView(root: View): RemoteSurfaceView? {
    if (root is RemoteSurfaceView) return root
    if (root is ViewGroup) {
        for (i in 0 until root.childCount) {
            findRemoteSurfaceView(root.getChildAt(i))?.let { return it }
        }
    }
    return null
}
