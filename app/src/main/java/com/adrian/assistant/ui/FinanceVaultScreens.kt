package com.adrian.assistant.ui

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.R
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianVaultStore
import com.adrian.assistant.core.VoltStore
import com.adrian.assistant.core.VoltTransaction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoltScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("adrian_preferences", Context.MODE_PRIVATE) }
    val store = remember { VoltStore.get(ctx) }
    var refresh by remember { mutableIntStateOf(0) }
    var hideBalance by remember { mutableStateOf(prefs.getBoolean("volt_hide_balance", false)) }
    var filter by remember { mutableStateOf("All") }
    var query by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf<VoltTransaction?>(null) }

    val transactions = remember(refresh) { store.all() }
    val sent = remember(transactions) { transactions.filter { it.type == "Sent" }.sumOf { it.amount } }
    val received = remember(transactions) { transactions.filter { it.type == "Received" }.sumOf { it.amount } }
    val fees = remember(transactions) { transactions.sumOf { it.fee } }
    val balance = remember(refresh) { store.latestBalance() }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportCsv().toByteArray(Charsets.UTF_8)) }
                Toast.makeText(ctx, "VOLT transactions exported to CSV", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(ctx, "Export failed: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val shown = transactions.asReversed().filter {
        (filter == "All" || it.type == filter) &&
            (query.isBlank() || (it.counterparty + " " + it.id + " " + it.account).contains(query, true))
    }

    fun mask(v: String) = if (hideBalance) "KSh ••••" else v

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("VOLT Finance", onBack = { AdrianHub.screen = "home" }) {
            IconButton(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("volt_add_button")
            ) {
                Icon(Icons.Rounded.Add, "Log transaction", tint = AdColors.Teal)
            }
        }

        LazyColumn(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Hero Balance Card with custom generated fintech silk-ribbon artwork
            item {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color(0xFF0E1318))
                        .border(1.dp, AdColors.Mint.copy(alpha = 0.28f), RoundedCornerShape(24.dp))
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_volt_banner),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize().alpha(0.75f)
                    )
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "M-PESA RECORDED BALANCE",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdColors.Mint
                            )
                            Spacer(Modifier.weight(1f))
                            IconButton(
                                onClick = {
                                    hideBalance = !hideBalance
                                    prefs.edit().putBoolean("volt_hide_balance", hideBalance).apply()
                                }
                            ) {
                                Icon(
                                    if (hideBalance) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    if (hideBalance) "Show amounts" else "Hide amounts",
                                    tint = AdColors.TextPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Text(
                            when {
                                hideBalance -> "KSh ••••••"
                                balance != null -> "KSh ${String.format(Locale.US, "%,.2f", balance)}"
                                else -> "No balance yet"
                            },
                            fontFamily = MonoFont,
                            color = AdColors.TextPrimary,
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Latest balance parsed from confirmations · Encrypted on device",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdColors.Muted
                        )
                    }
                }
            }

            // Metrics Grid + Cash Flow Chart
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VoltMetricCard(
                        "RECEIVED",
                        mask("KSh ${String.format(Locale.US, "%,.0f", received)}"),
                        AdColors.Mint,
                        Modifier.weight(1f)
                    )
                    VoltMetricCard(
                        "SENT",
                        mask("KSh ${String.format(Locale.US, "%,.0f", sent)}"),
                        AdColors.Amber,
                        Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    VoltMetricCard(
                        "FEES PAID",
                        mask("KSh ${String.format(Locale.US, "%,.0f", fees)}"),
                        AdColors.Danger,
                        Modifier.weight(1f)
                    )
                    VoltMetricCard(
                        "ENTRIES",
                        transactions.size.toString(),
                        AdColors.Teal,
                        Modifier.weight(1f)
                    )
                }
            }

            if (sent + received > 0.0) {
                item {
                    CashFlowChartCard(received = received, sent = sent, fees = fees, hidden = hideBalance)
                }
            }

            // Filter Chips + Export + Search
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("All", "Received", "Sent").forEach { f ->
                        val on = filter == f
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (on) AdColors.Teal.copy(alpha = 0.16f) else AdColors.Panel)
                                .border(1.dp, if (on) AdColors.Teal.copy(alpha = 0.55f) else AdColors.Hairline, RoundedCornerShape(13.dp))
                                .clickable { filter = f },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                f,
                                fontFamily = BodyFont,
                                fontSize = 12.sp,
                                fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                                color = if (on) AdColors.TextPrimary else AdColors.Muted
                            )
                        }
                    }
                    Box(
                        Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AdColors.Panel)
                            .border(1.dp, AdColors.Hairline, RoundedCornerShape(14.dp))
                            .clickable {
                                if (transactions.isEmpty()) Toast.makeText(ctx, "No transactions to export yet", Toast.LENGTH_SHORT).show()
                                else exportCsvLauncher.launch("adrian-volt-export.csv")
                            }
                            .testTag("volt_export_csv"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Download, "Export CSV", tint = AdColors.Teal, modifier = Modifier.size(20.dp))
                    }
                }
            }

            item {
                SearchBox(query, "Search recipient, account, or ID…") { query = it }
            }

            if (shown.isEmpty()) {
                item {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .obsidianSurface(20.dp)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(Icons.Rounded.AccountBalanceWallet, null, tint = AdColors.Subtle, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(10.dp))
                        Text(
                            if (transactions.isEmpty()) "No transactions recorded yet" else "No matching entries",
                            style = MaterialTheme.typography.titleMedium,
                            color = AdColors.TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (transactions.isEmpty()) "Allow notification access to auto-capture M-PESA confirmations, or tap + to log one manually."
                            else "Try clearing your search or filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AdColors.Muted,
                            textAlign = TextAlign.Center
                        )
                        if (transactions.isEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            GradientButton("Log transaction", { showAddDialog = true }, icon = Icons.Rounded.Add)
                        }
                    }
                }
            } else {
                items(shown, key = { it.id }) { tx ->
                    val isSent = tx.type == "Sent"
                    val accent = if (isSent) AdColors.Amber else AdColors.Mint
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .obsidianSurface(18.dp)
                            .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isSent) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                tx.counterparty,
                                style = MaterialTheme.typography.titleMedium,
                                color = AdColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${tx.id} · ${tx.date} ${tx.time}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AdColors.Subtle
                            )
                            Text(
                                "Fee: ${mask("KSh ${String.format(Locale.US, "%,.2f", tx.fee)}")}" +
                                    (tx.balance?.let { " · Bal: ${mask("KSh ${String.format(Locale.US, "%,.2f", it)}")}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = AdColors.Muted
                            )
                        }
                        Text(
                            (if (isSent) "−" else "+") + mask("${String.format(Locale.US, "%,.0f", tx.amount)}"),
                            fontFamily = MonoFont,
                            color = accent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        IconButton(onClick = { confirmDelete = tx }) {
                            Icon(Icons.Rounded.DeleteOutline, "Delete transaction", tint = AdColors.Subtle, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(14.dp)) }
        }
    }

    if (showAddDialog) {
        AddVoltTransactionDialog(
            onDismiss = { showAddDialog = false },
            onSave = { tx ->
                store.add(tx)
                refresh++
                showAddDialog = false
                Toast.makeText(ctx, "Saved to VOLT", Toast.LENGTH_SHORT).show()
            }
        )
    }

    confirmDelete?.let { tx ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text("Delete ${tx.id}?") },
            text = { Text("Remove this ${tx.type.lowercase()} entry for ${tx.counterparty} from VOLT?") },
            confirmButton = {
                TextButton(onClick = { store.delete(tx.id); refresh++; confirmDelete = null }) {
                    Text("Delete", color = AdColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = AdColors.Muted) }
            }
        )
    }
}

@Composable
private fun CashFlowChartCard(received: Double, sent: Double, fees: Double, hidden: Boolean) {
    val total = (received + sent + fees).coerceAtLeast(1.0)
    Column(Modifier.fillMaxWidth().obsidianSurface(18.dp).padding(14.dp)) {
        Text("CASH FLOW RATIO", style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
        Spacer(Modifier.height(10.dp))
        Canvas(Modifier.fillMaxWidth().height(12.dp)) {
            val w = size.width
            val h = size.height
            val recW = (received / total * w).toFloat()
            val sentW = (sent / total * w).toFloat()
            val feeW = (fees / total * w).toFloat().coerceAtLeast(if (fees > 0) 6f else 0f)
            drawRoundRect(color = AdColors.PanelHigh, size = Size(w, h), cornerRadius = CornerRadius(h / 2, h / 2))
            if (recW > 0f) drawRoundRect(color = AdColors.Mint, size = Size(recW, h), cornerRadius = CornerRadius(h / 2, h / 2))
            if (sentW > 0f) drawRoundRect(
                color = AdColors.Amber,
                topLeft = androidx.compose.ui.geometry.Offset(recW, 0f),
                size = Size(sentW, h),
                cornerRadius = CornerRadius(if (recW == 0f) h / 2 else 2f, if (recW == 0f) h / 2 else 2f)
            )
            if (feeW > 0f) drawRoundRect(
                color = AdColors.Danger,
                topLeft = androidx.compose.ui.geometry.Offset((recW + sentW).coerceAtMost(w - feeW), 0f),
                size = Size(feeW, h),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
        Spacer(Modifier.height(8.dp))
        val net = received - sent - fees
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (hidden) "Net: ••••" else "Net: ${if (net >= 0) "+" else "−"}KSh ${String.format(Locale.US, "%,.2f", kotlin.math.abs(net))}",
                fontFamily = MonoFont,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (net >= 0) AdColors.Mint else AdColors.Danger,
                modifier = Modifier.weight(1f)
            )
            Text(
                "${((received / total) * 100).toInt()}% in · ${((sent / total) * 100).toInt()}% out",
                style = MaterialTheme.typography.labelSmall,
                color = AdColors.Muted
            )
        }
    }
}

@Composable
private fun VoltMetricCard(label: String, value: String, accent: Color, modifier: Modifier) {
    Column(modifier.obsidianSurface(18.dp).padding(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusDot(accent, 6.dp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = AdColors.Subtle)
        }
        Spacer(Modifier.height(5.dp))
        Text(value, fontFamily = MonoFont, color = AdColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddVoltTransactionDialog(onDismiss: () -> Unit, onSave: (VoltTransaction) -> Unit) {
    var type by remember { mutableStateOf("Sent") }
    var amount by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var fee by remember { mutableStateOf("0") }
    var error by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AdColors.Panel,
        titleContentColor = AdColors.TextPrimary,
        textContentColor = AdColors.Muted,
        title = { Text("Log Transaction", fontFamily = DisplayFont) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Sent", "Received").forEach { t ->
                        val on = type == t
                        Box(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (on) AdColors.Teal.copy(alpha = 0.2f) else AdColors.PanelElevated)
                                .border(1.dp, if (on) AdColors.Teal else AdColors.Hairline, RoundedCornerShape(12.dp))
                                .clickable { type = t },
                            contentAlignment = Alignment.Center
                        ) { Text(t, color = if (on) AdColors.Teal else AdColors.Muted, fontWeight = FontWeight.SemiBold) }
                    }
                }
                OutlinedTextField(
                    value = party, onValueChange = { party = it },
                    label = { Text("Recipient / Sender") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it; error = "" },
                    label = { Text("Amount (KSh)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fee, onValueChange = { fee = it },
                    label = { Text("Fee (KSh, optional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
                )
                if (error.isNotBlank()) Text(error, color = AdColors.Amber, fontSize = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val amt = amount.replace(",", "").toDoubleOrNull()
                if (party.isBlank() || amt == null || amt <= 0.0) {
                    error = "Enter a valid counterparty and amount."
                } else {
                    val now = Date()
                    val date = SimpleDateFormat("dd/MM/yy", Locale.US).format(now)
                    val time = SimpleDateFormat("h:mm a", Locale.US).format(now)
                    val id = "MAN${(System.currentTimeMillis() % 1000000L).toString().padStart(6, '0')}"
                    onSave(
                        VoltTransaction(
                            id = id,
                            type = type,
                            amount = amt,
                            counterparty = party.trim(),
                            account = "Manual",
                            date = date,
                            time = time,
                            balance = null,
                            fee = fee.replace(",", "").toDoubleOrNull() ?: 0.0
                        )
                    )
                }
            }) { Text("Save", color = AdColors.Teal, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = AdColors.Muted) } }
    )
}

// ───────────────────────── VAULT ─────────────────────────

@Composable
fun VaultScreen() {
    val ctx = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val store = remember { AdrianVaultStore.get(ctx) }
    var unlocked by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var setupConfirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var title by remember { mutableStateOf("") }
    var body by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    val notes = remember(refresh, unlocked) { if (unlocked) store.notes() else emptyList() }
    var confirmDelete by remember { mutableStateOf<Long?>(null) }

    val filtered = notes.filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        ScreenHeader("VAULT", onBack = { AdrianHub.screen = "home" }) {
            if (unlocked) {
                IconButton(onClick = { unlocked = false; pin = "" }) {
                    Icon(Icons.Rounded.Lock, "Lock vault", tint = AdColors.Amber)
                }
            }
        }
        if (!unlocked) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(10.dp))
                Image(
                    painter = painterResource(id = R.drawable.img_vault_shield),
                    contentDescription = "VAULT security shield",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(152.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .border(1.dp, AdColors.Teal.copy(alpha = 0.25f), RoundedCornerShape(32.dp))
                )
                Spacer(Modifier.height(16.dp))
                Column(
                    Modifier
                        .fillMaxWidth()
                        .obsidianSurface(24.dp, highlighted = true)
                        .padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        if (store.hasPassword()) "Unlock your vault" else "Create vault password",
                        style = MaterialTheme.typography.headlineMedium,
                        color = AdColors.TextPrimary
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "AES-encrypted private notes stored strictly on this device with PBKDF2 protection.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdColors.Muted,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { pin = it; error = "" },
                        label = { Text("Vault password") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (!store.hasPassword()) {
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = setupConfirm,
                            onValueChange = { setupConfirm = it; error = "" },
                            label = { Text("Confirm password") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (error.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(error, color = AdColors.Danger, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    GradientButton(
                        if (store.hasPassword()) "Unlock VAULT" else "Create encrypted vault",
                        {
                            if (store.hasPassword()) {
                                if (store.verify(pin)) { unlocked = true; pin = "" } else error = "Incorrect password."
                            } else if (pin.length < 6) error = "Use at least 6 characters."
                            else if (pin != setupConfirm) error = "Passwords do not match."
                            else { store.setPassword(pin); unlocked = true; pin = ""; setupConfirm = "" }
                        },
                        Modifier.fillMaxWidth(),
                        Icons.Rounded.LockOpen
                    )
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item {
                    Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
                        Text("NEW ENCRYPTED NOTE", style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = title, onValueChange = { title = it },
                            label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = body, onValueChange = { body = it },
                            label = { Text("Private note") }, minLines = 3, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        GradientButton("Save securely", {
                            runCatching { store.save(title.trim(), body.trim()) }
                                .onSuccess { title = ""; body = ""; error = ""; refresh++ }
                                .onFailure { error = it.message ?: "Could not save." }
                        }, Modifier.fillMaxWidth(), Icons.Rounded.Lock)
                        if (error.isNotBlank()) Text(error, color = AdColors.Amber, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                if (notes.isNotEmpty()) {
                    item { SearchBox(query, "Search vault notes…") { query = it } }
                }
                item { SectionLabel("Saved items (${filtered.size})") }
                items(filtered, key = { it.id }) { n ->
                    Column(Modifier.fillMaxWidth().obsidianSurface(18.dp).padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(n.title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(n.body))
                                Toast.makeText(ctx, "Note copied", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Rounded.ContentCopy, "Copy note", tint = AdColors.Muted, modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { confirmDelete = n.id }) {
                                Icon(Icons.Rounded.DeleteOutline, "Delete note", tint = AdColors.Danger, modifier = Modifier.size(19.dp))
                            }
                        }
                        Text(n.body, style = MaterialTheme.typography.bodyMedium, color = AdColors.Muted)
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
        }
    }

    confirmDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            containerColor = AdColors.Panel,
            titleContentColor = AdColors.TextPrimary,
            textContentColor = AdColors.Muted,
            title = { Text("Delete this note?") },
            text = { Text("This permanently removes the encrypted note from this device.") },
            confirmButton = {
                TextButton(onClick = { store.delete(id); refresh++; confirmDelete = null }) {
                    Text("Delete", color = AdColors.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel", color = AdColors.Muted) }
            }
        )
    }
}
