package com.example.share

import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat

sealed interface SharedPayload {
    data class Text(
        val text: String,
        val subject: String?
    ) : SharedPayload

    data class Images(
        val uris: List<Uri>,
        val caption: String?
    ) : SharedPayload
}

object ShareIntentParser {

    fun parse(intent: Intent?): SharedPayload? {
        if (intent == null) return null
        val action = intent.action ?: return null
        val type = intent.type.orEmpty()

        return when {
            action == Intent.ACTION_SEND && type.startsWith("text/") -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()
                if (text.isNotEmpty() || !subject.isNullOrBlank()) {
                    SharedPayload.Text(text = text, subject = subject)
                } else {
                    null
                }
            }

            action == Intent.ACTION_SEND && type.startsWith("image/") -> {
                val uris = extractSingleImageUris(intent)
                val caption = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (uris.isNotEmpty()) {
                    SharedPayload.Images(uris = uris, caption = caption)
                } else {
                    null
                }
            }

            action == Intent.ACTION_SEND_MULTIPLE && type.startsWith("image/") -> {
                val uris = extractMultipleImageUris(intent)
                val caption = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (uris.isNotEmpty()) {
                    SharedPayload.Images(uris = uris, caption = caption)
                } else {
                    null
                }
            }

            else -> null
        }
    }

    private fun extractSingleImageUris(intent: Intent): List<Uri> {
        val extraUri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        if (extraUri != null) return listOf(extraUri)

        val clipData = intent.clipData ?: return emptyList()
        return buildList {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let(::add)
            }
        }
    }

    private fun extractMultipleImageUris(intent: Intent): List<Uri> {
        val extraUris = IntentCompat.getParcelableArrayListExtra(
            intent,
            Intent.EXTRA_STREAM,
            Uri::class.java
        ).orEmpty()

        if (extraUris.isNotEmpty()) return extraUris.distinct()

        val clipData = intent.clipData ?: return emptyList()
        return buildList {
            for (i in 0 until clipData.itemCount) {
                clipData.getItemAt(i).uri?.let(::add)
            }
        }.distinct()
    }
}
