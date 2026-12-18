package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.InventoryListing
import com.example.data.InventoryViewModel
import com.example.data.OutboxEntry
import com.example.shop.LegacyPlan
import com.example.shop.ShopResult
import com.example.shop.ShopSync
import com.example.ui.theme.BoneWhite
import com.example.ui.theme.CinematicBlack
import com.example.ui.theme.CinematicCharcoalLight
import com.example.ui.theme.CountryAmber
import com.example.ui.theme.CountryOrange
import com.example.ui.theme.MutedBone
import com.example.ui.theme.SmoothRed
import kotlinx.coroutines.launch

@Composable
fun UploadFromPhoneDialog(viewModel: InventoryViewModel, onFixInForm: (InventoryListing) -> Unit, onDismiss: () -> Unit) {
    val rows by viewModel.legacyRows.collectAsState()
    val outbox by viewModel.outbox.collectAsState()
    val ready = rows.count { it.queuedAs == null && it.plan is LegacyPlan.Ready }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Upload items from this phone") },
        text = {
            Column {
                Text(
                    "These were logged on this phone before the shop system. Uploading copies them into the shop system; " +
                        "nothing is deleted from this phone. Items with gaps stay here until they're completed.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(rows, key = { it.old.id }) { row ->
                        val old = row.old
                        Column(modifier = Modifier.testTag("legacy_${old.id}")) {
                            Text(listOf(old.year, old.make, old.model).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Item ${old.barcode}" }, fontWeight = FontWeight.Bold)
                            val queued = row.queuedAs
                            when {
                                queued != null -> {
                                    val entries = outbox.filter { it.itemId == queued }
                                    Text(
                                        when {
                                            entries.any { it.state == OutboxEntry.STATE_NEEDS_ATTENTION } -> "Needs attention — see the red banner."
                                            entries.isNotEmpty() -> "Waiting to send."
                                            else -> "In the shop system."
                                        },
                                        color = MutedBone, style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                row.plan is LegacyPlan.Ready -> Text("Ready to upload.", color = MutedBone, style = MaterialTheme.typography.bodySmall)
                                row.plan is LegacyPlan.CantUpload -> {
                                    Text("Can't upload yet: ${row.plan.reasons.joinToString("; ")}.", color = CountryAmber, style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = { onFixInForm(old) }) { Text("Complete it in the form") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { viewModel.uploadLegacyItems() }, enabled = ready > 0, modifier = Modifier.testTag("legacy_upload_button")) {
                Text(if (ready > 0) "Upload $ready ${if (ready == 1) "item" else "items"}" else "Nothing ready")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}

// What "Delete" means for an item depends on whether it ever reached the shop system.
@Composable
fun RemoveListingDialog(viewModel: InventoryViewModel, listing: InventoryListing, onDone: (String?) -> Unit) {
    val name = "${listing.year} ${listing.make} ${listing.model}".trim()
    when (viewModel.removalFor(listing)) {
        InventoryViewModel.Removal.NOT_SENT_YET -> AlertDialog(
            onDismissRequest = { onDone(null) },
            title = { Text("Remove $name?") },
            text = { Text("It hasn't reached the shop system yet, so it will be gone from this phone.") },
            confirmButton = { TextButton(onClick = { viewModel.removeUnsentListing(listing); onDone("Removed $name.") }) { Text("Remove", color = SmoothRed) } },
            dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Keep it") } }
        )
        InventoryViewModel.Removal.NEEDS_OWNER -> AlertDialog(
            onDismissRequest = { onDone(null) },
            title = { Text("Only the owner can remove this") },
            text = { Text("$name is in the shop system. Ask the owner to retire it; they'll need to give a reason.") },
            confirmButton = { TextButton(onClick = { onDone(null) }) { Text("OK") } }
        )
        InventoryViewModel.Removal.OWNER_RETIRES -> {
            var reason by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { onDone(null) },
                title = { Text("Retire $name?") },
                text = {
                    Column {
                        Text("It leaves the listing file but stays in the shop's records as Retired.")
                        OutlinedTextField(
                            value = reason, onValueChange = { reason = it }, label = { Text("Reason (required)") },
                            modifier = Modifier.fillMaxWidth().testTag("retire_reason")
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.retireListing(listing, reason); onDone("Retired $name.") }, enabled = reason.isNotBlank()) {
                        Text("Retire", color = SmoothRed)
                    }
                },
                dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel") } }
            )
        }
    }
}

// One line per thing the employee should know about the shop system. Nothing shown when all is well.
@Composable
fun ShopStatusBanner(viewModel: InventoryViewModel, onOpenAttention: () -> Unit, onOpenUpload: () -> Unit) {
    val outbox by viewModel.outbox.collectAsState()
    val problem by viewModel.syncProblem.collectAsState()
    val legacy by viewModel.legacyRows.collectAsState()
    val waiting = outbox.count { it.state == OutboxEntry.STATE_PENDING }
    val attention = outbox.count { it.state == OutboxEntry.STATE_NEEDS_ATTENTION }
    val notUploaded = legacy.count { it.queuedAs == null }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (problem != null) {
            BannerRow(
                text = if (waiting > 0) "Shop system offline — $waiting ${if (waiting == 1) "change" else "changes"} waiting on this phone. $problem"
                else "Shop system offline. $problem",
                color = CountryAmber, action = "Try now", onClick = { viewModel.syncSoon() }, tag = "banner_offline"
            )
        } else if (waiting > 0) {
            BannerRow("Sending $waiting ${if (waiting == 1) "change" else "changes"} to the shop system…", MutedBone, null, null, "banner_sending")
        }
        if (attention > 0) {
            BannerRow(
                "$attention ${if (attention == 1) "change needs" else "changes need"} your attention — the shop system didn't accept ${if (attention == 1) "it" else "them"}.",
                SmoothRed, "Review", onOpenAttention, "banner_attention"
            )
        }
        if (notUploaded > 0) {
            BannerRow(
                "$notUploaded ${if (notUploaded == 1) "item" else "items"} from before the shop system ${if (notUploaded == 1) "is" else "are"} only on this phone.",
                CountryOrange, "Upload", onOpenUpload, "banner_upload"
            )
        }
    }
}

@Composable
private fun BannerRow(text: String, color: androidx.compose.ui.graphics.Color, action: String?, onClick: (() -> Unit)?, tag: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.18f))
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(text, color = BoneWhite, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
    }
}
