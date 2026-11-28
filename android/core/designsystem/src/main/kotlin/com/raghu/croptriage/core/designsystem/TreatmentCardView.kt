package com.raghu.croptriage.core.designsystem

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Agriculture
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Science
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.raghu.croptriage.core.model.ChemicalOption
import com.raghu.croptriage.core.model.TreatmentCard

/**
 * A vetted treatment card. Doses are shown exactly as the source states them, in a table-like layout,
 * never re-worded. Organic and field steps come first on purpose: they are the safer first action.
 */
@Composable
fun TreatmentCardView(card: TreatmentCard, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!card.reviewed) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                    Text(
                        "Not yet reviewed by an agronomist. Confirm with your local Krishi Vigyan Kendra before spraying.",
                        Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
        }
        Text(card.summary, style = MaterialTheme.typography.bodyLarge)
        SectionCard("Check these signs", Icons.Default.Search) { BulletList(card.symptoms) }
        if (card.cultural.isNotEmpty()) SectionCard("Do this first", Icons.Default.Agriculture) { BulletList(card.cultural) }
        if (card.organic.isNotEmpty()) SectionCard("Organic options", Icons.Default.Eco) { BulletList(card.organic) }
        if (card.chemical.isNotEmpty()) SectionCard("If it keeps spreading: spray", Icons.Default.Science) {
            card.chemical.forEachIndexed { i, c ->
                if (i > 0) HorizontalDivider()
                ChemicalRow(c)
            }
        }
        if (card.safety.isNotEmpty()) SectionCard(
            "Safety", Icons.Default.HealthAndSafety,
            containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
        ) { BulletList(card.safety) }
        SourceLine(card)
    }
}

@Composable
private fun ChemicalRow(c: ChemicalOption) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(c.product, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row {
            Text("Dose: ", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(c.dose, style = MaterialTheme.typography.bodyLarge)
        }
        if (c.interval.isNotBlank()) Text(c.interval, style = MaterialTheme.typography.bodyMedium)
        if (c.notes.isNotBlank()) Row(verticalAlignment = Alignment.Top) {
            Icon(Icons.Default.WarningAmber, null, Modifier.padding(end = 4.dp), tint = StatusColors.warning)
            Text(c.notes, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun SourceLine(card: TreatmentCard) {
    val context = LocalContext.current
    Column {
        Text("Source: ${card.sourceTitle} · checked ${card.checkedOn}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (card.sourceUrl.isNotBlank()) TextButton(onClick = {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(card.sourceUrl))) }
        }) {
            Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
            Text("Open source", Modifier.padding(start = 6.dp))
        }
    }
}

/** Human name for a model label when no card exists ("tomato_leaf_mold" -> "Tomato leaf mold"). */
fun prettyLabel(label: String): String = if (label == com.raghu.croptriage.core.model.UNKNOWN_LABEL) "Not recognised"
else label.replace('_', ' ').replaceFirstChar { it.uppercase() }
