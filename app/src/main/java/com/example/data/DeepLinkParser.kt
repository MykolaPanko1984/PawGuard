package com.example.data

import android.content.Intent

/**
 * Shared production parser for PawGuard animal deep links coming from either
 * notification extras ([NotificationHelper.EXTRA_ANIMAL_ID]) or custom URIs
 * (`pawguard://animal/{animalId}`).
 */
object DeepLinkParser {
    private val VALID_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,128}$")

    fun extractAnimalId(intent: Intent?): String? {
        if (intent == null) return null

        val fromExtra = intent.getStringExtra(NotificationHelper.EXTRA_ANIMAL_ID)
            ?.trim()
            ?.takeIf { isValidAnimalId(it) }
        if (fromExtra != null) return fromExtra

        val data = intent.data ?: return null
        if (!data.scheme.equals("pawguard", ignoreCase = true)) return null
        if (!data.host.equals("animal", ignoreCase = true)) return null

        val segments = data.pathSegments.orEmpty().map { it.trim() }.filter { it.isNotEmpty() }
        if (segments.size != 1) return null

        return segments.first().takeIf { isValidAnimalId(it) }
    }

    fun isValidAnimalId(rawId: String?): Boolean {
        val candidate = rawId?.trim() ?: return false
        return candidate.isNotEmpty() && VALID_ID_REGEX.matches(candidate)
    }
}
