package com.example.notivib.domain.util

/** One line of the status notification for a notice: "title · body", without repeating the title inside the body. */
fun protectedNoticeLine(title: String, text: String): String {
    val rawTitle = if (title.isNotEmpty() && title != "No Title") title.replace("\n", " ").trim() else ""
    val rawBody = text.replace("\n", " ").trim()

    val cleanBody = if (rawTitle.isNotEmpty() && rawBody.startsWith(rawTitle, ignoreCase = true)) {
        rawBody.substring(rawTitle.length).trim().removePrefix(":").trim().removePrefix("-").trim()
    } else {
        rawBody
    }

    return when {
        rawTitle.isNotEmpty() && cleanBody.isNotEmpty() && !rawTitle.equals(cleanBody, ignoreCase = true) ->
            "$rawTitle · $cleanBody"
        rawTitle.isNotEmpty() -> rawTitle
        else -> cleanBody
    }
}
