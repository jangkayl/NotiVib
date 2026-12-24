package com.example.notivib.presentation.components

import androidx.compose.runtime.Composable

/** What a risky setting does, shown before it can be turned on. */
class Explanation(
    val title: String,
    val body: String,
    val confirmLabel: String,
    val onConfirm: () -> Unit
)

@Composable
fun ExplainFirstDialog(explanation: Explanation?, onClose: () -> Unit) {
    if (explanation == null) return
    VibConfirmDialog(
        title = explanation.title,
        body = explanation.body,
        primaryLabel = explanation.confirmLabel,
        onPrimaryClick = {
            onClose()
            explanation.onConfirm()
        },
        secondaryLabel = "Not now",
        onSecondaryClick = onClose,
        onDismissRequest = onClose
    )
}

object Explanations {
    fun persistentNotification(onConfirm: () -> Unit) = Explanation(
        title = "Keep a notification pinned?",
        body = "A NotiVib notification stays in your shade all the time, so Android is less likely to close the app and miss a message. It can use a little more battery.",
        confirmLabel = "Turn on",
        onConfirm = onConfirm
    )

    fun unrestrictedBattery(onConfirm: () -> Unit) = Explanation(
        title = "Run without battery limits?",
        body = "Android pauses apps to save battery, mostly while the screen is off. This exempts NotiVib so alarms are not delayed or missed. Your phone may use more battery, and some phones still close apps anyway. You can undo it in the app's battery settings.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun notificationAccess(onConfirm: () -> Unit) = Explanation(
        title = "Let NotiVib read notifications?",
        body = "It will see every notification on this phone, including messages, sender names and one-time codes, and can dismiss them. NotiVib has no internet access, so nothing leaves your phone. You can take this back in Android settings.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun drawOverApps(onConfirm: () -> Unit) = Explanation(
        title = "Show over other apps?",
        body = "NotiVib will be able to cover whatever you are doing. It uses this to put the alarm screen in front of you when a rule matches.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun fullScreenAlarms(onConfirm: () -> Unit) = Explanation(
        title = "Allow full-screen alarms?",
        body = "An alarm can wake your screen and take it over, even while the phone is locked. The matched message may be readable there by anyone holding your phone.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun autostart(onConfirm: () -> Unit) = Explanation(
        title = "Let NotiVib start by itself?",
        body = "Your phone will let NotiVib start again after a restart or after it is closed, so rules keep working. It can use more battery.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun popUpPermissions(onConfirm: () -> Unit) = Explanation(
        title = "Allow background pop-ups?",
        body = "NotiVib will be able to open its alarm screen while you are using other apps or the phone is locked.",
        confirmLabel = "Continue",
        onConfirm = onConfirm
    )

    fun muteOutsideSchedule(onConfirm: () -> Unit) = Explanation(
        title = "Delete notifications off hours?",
        body = "Outside this rule's hours, every notification from this app is removed as it arrives. You will not see it in your shade and cannot bring it back there, only find it inside the app. Check your hours first.",
        confirmLabel = "Turn on",
        onConfirm = onConfirm
    )

    fun autoStop(onConfirm: () -> Unit) = Explanation(
        title = "Let the alarm give up?",
        body = "The alarm stops after 10 minutes even if nobody acknowledged it. If you are asleep or away longer than that, you could miss it.",
        confirmLabel = "Turn on",
        onConfirm = onConfirm
    )
}
