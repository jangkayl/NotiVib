package com.example.notivib.domain.manager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.notivib.MainActivity
import com.example.notivib.domain.repository.ProtectedNotice
import com.example.notivib.domain.repository.MAX_PROTECTED_NOTICES
import com.example.notivib.domain.repository.ProtectedNoticeRepository
import com.example.notivib.domain.util.protectedNoticeLine
import com.example.notivib.framework.receiver.ProtectedNoticeReceiver
import com.example.notivib.framework.utils.ReminderDiagnostics
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object ProtectedNoticeManager {

    private const val CHANNEL_ID = "protected_notice_channel"

    // Fixed id for the single summary notification. Kept clear of
    // ActiveAlarmService (1001) and EngineForegroundService (2).
    private const val SUMMARY_ID = 3

    private const val ACK_ALL_REQUEST_CODE = -1
    private const val REPOST_REQUEST_CODE = -2

    private val refreshMutex = Mutex()

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface ProtectedNoticeRepositoryEntryPoint {
        fun protectedNoticeRepository(): ProtectedNoticeRepository
    }

    private fun getRepository(context: Context): ProtectedNoticeRepository {
        return EntryPointAccessors.fromApplication(
            context.applicationContext,
            ProtectedNoticeRepositoryEntryPoint::class.java
        ).protectedNoticeRepository()
    }

    fun ensureChannelCreated(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Protected Notifications",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Re-reads the stored notices and posts (or cancels) the single protected-notifications status
     * notification. Reading and posting happen under one lock, so a stale refresh can never bring the
     * notification back after an acknowledge. Tapping it opens the in-app Protected Messages screen.
     * Returns the number of pending notices.
     */
    suspend fun refresh(context: Context): Int = refreshMutex.withLock {
        try {
            val repository = getRepository(context)
            val notices = repository.getAll()
            post(context, notices, repository.droppedCount())
            notices.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Includes SecurityException when POST_NOTIFICATIONS is denied.
            ReminderDiagnostics.log(context, "[Protect] FAILED: ${e.message}")
            0
        }
    }

    private fun post(context: Context, notices: List<ProtectedNotice>, dropped: Int) {
        if (notices.isEmpty()) {
            NotificationManagerCompat.from(context).cancel(SUMMARY_ID)
            return
        }

        ensureChannelCreated(context)

        val count = notices.size
        val latest = notices[0]
        val title = "Protected Notifications ($count)"
        val latestSnippet = if (latest.title.isNotEmpty() && latest.title != "No Title") {
            latest.title
        } else {
            latest.text
        }
        val contentText = if (count == 1) {
            "${latest.appName}: $latestSnippet"
        } else {
            "$count pending • Latest from ${latest.appName}: $latestSnippet"
        }

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(title)

        val maxLines = 5
        val displayNotices = notices.take(maxLines)
        displayNotices.forEach { notice ->
            // Spans, not HTML: message text containing "<" must survive as typed.
            val styledLine = SpannableStringBuilder("${notice.appName}:").apply {
                setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append(" ")
                append(protectedNoticeLine(notice.title, notice.text))
            }
            inboxStyle.addLine(styledLine)
        }

        val remaining = count - displayNotices.size
        val droppedNote = if (dropped > 0) " • $dropped oldest dropped (limit $MAX_PROTECTED_NOTICES)" else ""
        if (remaining > 0) {
            inboxStyle.setSummaryText("+$remaining more • Tap to view all$droppedNote")
        } else {
            inboxStyle.setSummaryText("$count protected$droppedNote")
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            putExtra(MainActivity.EXTRA_DESTINATION, MainActivity.DESTINATION_PROTECTED_NOTICES)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val ackAllIntent = Intent(context, ProtectedNoticeReceiver::class.java).apply {
            action = ProtectedNoticeReceiver.ACTION_ACK_ALL
        }
        val ackAllPendingIntent = PendingIntent.getBroadcast(
            context,
            ACK_ALL_REQUEST_CODE,
            ackAllIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val repostIntent = Intent(context, ProtectedNoticeReceiver::class.java).apply {
            action = ProtectedNoticeReceiver.ACTION_REPOST
        }
        val repostPendingIntent = PendingIntent.getBroadcast(
            context,
            REPOST_REQUEST_CODE,
            repostIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(contentText)
            .setStyle(inboxStyle)
            .setContentIntent(contentPendingIntent)
            .setWhen(latest.timeMillis)
            .setShowWhen(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDeleteIntent(repostPendingIntent)
            .addAction(0, "Acknowledge all", ackAllPendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(SUMMARY_ID, notification)
    }

    suspend fun acknowledgeSingle(context: Context, key: String) {
        try {
            getRepository(context).remove(key)
            refresh(context)
            ReminderDiagnostics.log(context, "[Protect] Acknowledged notice")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReminderDiagnostics.log(context, "[Protect] FAILED: ${e.message}")
        }
    }

    suspend fun acknowledgeAll(context: Context) {
        try {
            getRepository(context).clear()
            refresh(context)
            ReminderDiagnostics.log(context, "[Protect] Acknowledged all")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReminderDiagnostics.log(context, "[Protect] FAILED: ${e.message}")
        }
    }

    suspend fun restoreAll(context: Context, notices: List<ProtectedNotice>) {
        try {
            // Cleanup: clear any old per-conversation notifications from earlier versions.
            notices.forEach { notice ->
                NotificationManagerCompat.from(context).cancel(notice.notifId)
            }
            refresh(context)
            if (notices.isNotEmpty()) {
                ReminderDiagnostics.log(context, "[Protect] Restored ${notices.size} after reboot")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ReminderDiagnostics.log(context, "[Protect] FAILED: ${e.message}")
        }
    }
}
