/*
 * Copyright (C) 2026 DevEmperor (Dictate)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 */

package dev.patrickgold.florisboard.dictate.overlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import androidx.core.content.ContextCompat
import dev.patrickgold.florisboard.R
import dev.patrickgold.florisboard.lib.devtools.flogDebug

/**
 * Keep-alive foreground service (customization #7).
 *
 * The floating button lives entirely inside [DictateAccessibilityService]: the bubble is created in
 * its `onServiceConnected()` and is gone for good once that service is destroyed, with nothing that
 * brings it back. On the target device, swiping the app away from recents kills this app's process —
 * accessibility service included — and the button only returns after the user re-toggles the
 * accessibility service by hand.
 *
 * This service's only job is to hold the process open. A running foreground service makes the
 * process far harder for the system (and vendor task killers) to reap, so the accessibility service
 * in the same process survives the swipe. It does no work of its own: it posts a low-priority
 * ongoing notification and waits.
 *
 * It only runs while the accessibility service is actually enabled in the system settings — checked
 * on every start, because this service must never outlive the feature it protects. It is started by
 * [DictateAccessibilityService] when that service connects, and stopped when it is destroyed.
 */
class BubbleKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!isAccessibilityServiceEnabled()) {
            // Nothing to keep alive: the floating button's service is off, so this one must not
            // linger as a permanent notification for a feature the user has not enabled.
            flogDebug { "BubbleKeepAliveService: accessibility service not enabled, stopping" }
            stopSelf()
            return START_NOT_STICKY
        }
        val started = runCatching {
            createNotificationChannel()
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIF_ID, notification)
            }
        }.isSuccess
        if (!started) {
            // startForeground can still be refused (background-start limits on some devices). Fail
            // quietly: the button keeps working for this session, it just is not protected.
            flogDebug { "BubbleKeepAliveService: startForeground failed, stopping" }
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // The app was just swiped away — the exact moment this service exists for. Ask to be started
        // again so the system re-creates the process with the foreground service in it. This is a
        // best effort: a start from this callback is a background start and some devices refuse it.
        runCatching {
            ContextCompat.startForegroundService(
                applicationContext,
                Intent(applicationContext, BubbleKeepAliveService::class.java),
            )
        }
    }

    /** Whether the system settings list this app's [DictateAccessibilityService] as enabled. */
    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabled = runCatching {
            Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        }.getOrNull() ?: return false
        val expectedClass = DictateAccessibilityService::class.java.name
        return enabled.split(':').any { entry ->
            val component = ComponentName.unflattenFromString(entry) ?: return@any false
            component.packageName == packageName && component.className == expectedClass
        }
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, NOTIF_CHANNEL)
            .setSmallIcon(R.drawable.ic_dictate_overlay_mic)
            .setContentTitle(getString(R.string.floris_app_name))
            .setContentText(getString(R.string.dictate__overlay_notification_keep_alive))
            .setOngoing(true)
            .build()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(NOTIF_CHANNEL) != null) return
        val channel = NotificationChannel(
            NOTIF_CHANNEL,
            getString(R.string.dictate__overlay_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        // Deliberately not DictateAccessibilityService's NOTIF_ID: that one belongs to its
        // microphone foreground promotion while recording, and the two must not replace each other.
        private const val NOTIF_ID = 0xD1C8
        private const val NOTIF_CHANNEL = "dictate_overlay_recording"

        /** Starts the keep-alive service; a failed start never breaks the caller. */
        fun start(context: Context) {
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, BubbleKeepAliveService::class.java),
                )
            }
        }

        /** Stops the keep-alive service; a failed stop never breaks the caller. */
        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, BubbleKeepAliveService::class.java))
            }
        }
    }
}
