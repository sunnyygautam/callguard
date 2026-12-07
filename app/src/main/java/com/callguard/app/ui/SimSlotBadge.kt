package com.callguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callguard.app.R

/**
 * Compact Material 3 pill badge indicating whether a call was received/placed on **SIM 1**
 * or **SIM 2**, with distinct tonal color coding per slot for instant visual scanning.
 */
@Composable
internal fun SimSlotBadge(
    simSlot: Int,
    carrierName: String? = null,
    showCarrierName: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isSim1 = simSlot == 1
    val containerColor = if (isSim1) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.80f)
    } else {
        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
    }
    val contentColor = if (isSim1) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val borderColor = if (isSim1) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
    } else {
        MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)
    }

    val shortText = stringResource(R.string.sim_slot_short, simSlot)
    val cleanCarrier = carrierName?.trim().orEmpty()
    val displayText = if (
        showCarrierName &&
        cleanCarrier.isNotEmpty() &&
        !cleanCarrier.equals(shortText, ignoreCase = true) &&
        !cleanCarrier.equals("SIM$simSlot", ignoreCase = true)
    ) {
        stringResource(R.string.sim_slot_full, simSlot, cleanCarrier)
    } else {
        shortText
    }
    val accessibilityLabel = stringResource(R.string.cd_sim_slot, simSlot)

    Surface(
        shape = RoundedCornerShape(999.dp),
        color = containerColor,
        border = BorderStroke(0.75.dp, borderColor),
        modifier = modifier.semantics { contentDescription = accessibilityLabel }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SimCard,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = displayText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
