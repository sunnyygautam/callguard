package com.callguard.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.callguard.app.ui.theme.AvatarPastelDarkPairs
import com.callguard.app.ui.theme.AvatarPastelLightPairs
import kotlin.math.abs

/**
 * Google Phone–style circular contact avatar:
 * 1. Displays the real contact photo thumbnail when [photoUri] is present (via Coil).
 * 2. Falls back to a deterministic pastel circle with a single uppercase letter for alphabetic
 *    saved contact names (e.g., "A", "G", "S").
 * 3. Falls back to a soft neutral circle with a person silhouette for unsaved numbers or
 *    emoji/symbol-leading names.
 */
@Composable
internal fun ContactAvatar(
    displayName: String,
    photoUri: String?,
    isSavedContact: Boolean,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val leadingLetter = remember(displayName, isSavedContact) {
        if (!isSavedContact) {
            null
        } else {
            val trimmed = displayName.trim()
            val firstChar = trimmed.firstOrNull()
            if (firstChar != null && firstChar.isLetter()) {
                firstChar.uppercaseChar().toString()
            } else {
                null
            }
        }
    }

    val avatarPair = remember(displayName, isDark) {
        val palette = if (isDark) AvatarPastelDarkPairs else AvatarPastelLightPairs
        val hash = abs(displayName.lowercase().hashCode())
        palette[hash % palette.size]
    }

    val containerBg = if (leadingLetter != null) {
        avatarPair.first
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }

    val fontSize = when {
        size >= 54.dp -> 24.sp
        size >= 42.dp -> 18.sp
        else -> 15.sp
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(containerBg),
        contentAlignment = Alignment.Center
    ) {
        if (leadingLetter != null) {
            Text(
                text = leadingLetter,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = fontSize,
                    fontWeight = FontWeight.Normal
                ),
                color = avatarPair.second
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.54f)
            )
        }

        if (!photoUri.isNullOrBlank()) {
            AsyncImage(
                model = photoUri,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/**
 * Material 3 Expressive segmented card shape for grouped contact and call history rows:
 * outer corners are generously rounded while inner touching corners use a subtle radius.
 */
internal fun segmentedItemShape(
    index: Int,
    totalCount: Int,
    outerRadius: Dp = 22.dp,
    innerRadius: Dp = 4.dp
): RoundedCornerShape = when {
    totalCount <= 1 -> RoundedCornerShape(outerRadius)
    index == 0 -> RoundedCornerShape(
        topStart = outerRadius,
        topEnd = outerRadius,
        bottomStart = innerRadius,
        bottomEnd = innerRadius
    )
    index == totalCount - 1 -> RoundedCornerShape(
        topStart = innerRadius,
        topEnd = innerRadius,
        bottomStart = outerRadius,
        bottomEnd = outerRadius
    )
    else -> RoundedCornerShape(innerRadius)
}
