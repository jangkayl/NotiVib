package com.example.notivib.framework.utils

import android.app.Notification
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat

/** Reads a [StatusBarNotification] into a [NotificationInput]. Never throws: a malformed notification must not crash the listener. */
object NotificationInputReader {

    fun read(sbn: StatusBarNotification, activeNotifications: () -> Array<StatusBarNotification>?): NotificationInput {
        return try {
            readUnsafe(sbn, activeNotifications)
        } catch (e: Exception) {
            NotificationInput(
                key = sbn.key,
                packageName = sbn.packageName,
                postTime = sbn.postTime,
                title = "",
                conversationTitle = "",
                subText = "",
                text = "",
                bigText = "",
                messages = null,
                inboxLines = null,
                isNoise = false
            )
        }
    }

    private fun readUnsafe(sbn: StatusBarNotification, activeNotifications: () -> Array<StatusBarNotification>?): NotificationInput {
        val notification = sbn.notification
        val extras = notification.extras
        // getString returns null for a styled title, so read it as a CharSequence.
        val rawTitle = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val titleBig = extras.getCharSequence(Notification.EXTRA_TITLE_BIG)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""

        // Chat apps (Slack, WhatsApp, Teams, ...) put the message body in MessagingStyle or InboxStyle
        // rather than in EXTRA_TEXT alone.
        var conversationTitle = ""
        var messages: List<MessageSnapshot>? = null
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        if (messagingStyle != null) {
            conversationTitle = messagingStyle.conversationTitle?.toString() ?: ""
            val user = messagingStyle.user
            // The user's own replies sit in the same history and must never alarm.
            messages = messagingStyle.messages.filterNot { message ->
                val person = message.person
                person != null && (
                    (person.key != null && person.key == user.key) ||
                        (person.key == null && user.key == null && !person.name.isNullOrEmpty() && person.name.toString() == user.name.toString())
                    )
            }.map { message ->
                MessageSnapshot(
                    time = message.timestamp,
                    sender = message.person?.name?.toString() ?: "",
                    body = message.text?.toString() ?: ""
                )
            }
        }
        val inboxLines = extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.map { it.toString() }
            ?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }

        val isSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val noise = NoiseSignals(
            ongoing = notification.flags and Notification.FLAG_ONGOING_EVENT != 0,
            foregroundService = notification.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            progress = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
            media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION) ||
                extras.getString(Notification.EXTRA_TEMPLATE)?.endsWith("MediaStyle") == true,
            category = notification.category,
            groupSummaryWithChild = isSummary && hasActiveChild(sbn, activeNotifications)
        )

        return NotificationInput(
            key = sbn.key,
            packageName = sbn.packageName,
            postTime = sbn.postTime,
            title = rawTitle.ifEmpty { conversationTitle.ifEmpty { titleBig } },
            conversationTitle = conversationTitle,
            subText = subText,
            text = text,
            bigText = bigText,
            messages = messages,
            inboxLines = inboxLines,
            isNoise = noise.isNoise(),
            onlyAlertOnce = notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0,
            rereadNoise = !noise.progress && !noise.media && !noise.groupSummaryWithChild &&
                noise.category != "transport" && noise.category != "progress"
        )
    }

    private fun hasActiveChild(sbn: StatusBarNotification, activeNotifications: () -> Array<StatusBarNotification>?): Boolean {
        val active = try {
            activeNotifications()
        } catch (e: Exception) {
            null
        } ?: return false
        return active.any { other ->
            other.key != sbn.key &&
                other.packageName == sbn.packageName &&
                other.groupKey == sbn.groupKey &&
                other.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
        }
    }
}
