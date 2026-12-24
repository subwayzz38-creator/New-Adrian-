package com.adrian.assistant.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.ActionPolicy
import com.adrian.assistant.core.AdrianHub
import com.adrian.assistant.core.AdrianRoutine
import com.adrian.assistant.core.AdrianRoutineStore
import com.adrian.assistant.core.AdrianWorkspaceStore
import com.adrian.assistant.core.PendingStep
import com.adrian.assistant.core.RoutineRunner
import com.adrian.assistant.core.RoutineSchedule
import com.adrian.assistant.core.RoutineScheduler

/** Release 7.5: projects, grouped tasks with progress bar, notes, and local export / import. */
@Composable
fun WorkspaceScreen() {
    val ctx = LocalContext.current
    val store = remember { AdrianWorkspaceStore.get(ctx) }
    var refresh by remember { mutableIntStateOf(0) }
    var project by remember { mutableStateOf("Inbox") }
    var title by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteBody by remember { mutableStateOf("") }
    var newProject by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var confirmClear by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf<String?>(null) }

    val projects = remember(refresh) { store.projects() }
    val tasks = remember(refresh, project) { store.tasks().filter { it.project == project } }
    val notes = remember(refresh, project) { store.notes().filter { it.project == project } }
    val doneCount = tasks.count { it.done }
    val progress = if (tasks.isEmpty()) 0f else doneCount.toFloat() / tasks.size.toFloat()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) message = runCatching {
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.exportJson().toByteArray(Charsets.UTF_8)) }
            "Backup saved to the file you chose."
        }.getOrElse { "Export failed: " + (it.message ?: "unknown") }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: ByteArray(0)
            require(bytes.size <= 2_000_000) { "That file is too large for a workspace backup." }
            importText = String(bytes, Charsets.UTF_8)
        }.onFailure { message = "Couldn't read that file: " + (it.message ?: "unknown") }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Workspace", onBack = { AdrianHub.screen = "home" })

        // Project summary card
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp, highlighted = true).padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("PROJECT · ${project.uppercase()}", style = MaterialTheme.typography.labelSmall, color = AdColors.Teal)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        if (tasks.isEmpty()) "No tasks yet" else "$doneCount of ${tasks.size} completed",
                        style = MaterialTheme.typography.titleLarge,
                        color = AdColors.TextPrimary
                    )
                }
                Text(
                    "${(progress * 100).toInt()}%",
                    fontFamily = MonoFont,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = AdColors.Teal
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                color = AdColors.Teal,
                trackColor = AdColors.PanelHigh
            )
        }

        SectionLabel("Projects")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            projects.forEach { p -> Chip(p, p == project) { project = p } }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = newProject, onValueChange = { newProject = it },
                label = { Text("New project") }, singleLine = true,
                modifier = Modifier.weight(1f), textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
            )
            OutlineButton("Add", {
                store.addProject(newProject)
                if (newProject.isNotBlank()) project = newProject.trim()
                newProject = ""; refresh++
            })
        }
        if (project != "Inbox") {
            TextButton(onClick = { store.deleteProject(project); project = "Inbox"; refresh++ }) {
                Text("Delete “$project” (items move to Inbox)", color = AdColors.Amber, fontSize = 12.sp)
            }
        }

        SectionLabel("Tasks in $project")
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Phase7Input("Add a task…", title, { title = it })
            GradientButton("Add task", { store.add(title, project); title = ""; refresh++ }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        tasks.forEach { task ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 7.dp)
                    .obsidianSurface(16.dp)
                    .padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = task.done,
                    onCheckedChange = { store.toggle(task.id); refresh++ },
                    colors = CheckboxDefaults.colors(checkedColor = AdColors.Teal, checkmarkColor = Color(0xFF042F2E), uncheckedColor = AdColors.Subtle)
                )
                Text(
                    task.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (task.done) AdColors.Subtle else AdColors.TextPrimary,
                    textDecoration = if (task.done) TextDecoration.LineThrough else TextDecoration.None,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { store.remove(task.id); refresh++ }) {
                    Icon(Icons.Rounded.DeleteOutline, "Remove task", tint = AdColors.Subtle, modifier = Modifier.size(18.dp))
                }
            }
        }

        SectionLabel("Notes in $project")
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Phase7Input("Note title (optional)", noteTitle, { noteTitle = it })
            OutlinedTextField(
                value = noteBody, onValueChange = { noteBody = it },
                label = { Text("Note") }, minLines = 2, modifier = Modifier.fillMaxWidth(),
                textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
            )
            Spacer(Modifier.height(10.dp))
            GradientButton("Save note", { store.addNote(noteTitle, noteBody, project); noteTitle = ""; noteBody = ""; refresh++ }, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(8.dp))
        notes.forEach { n ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 7.dp)
                    .obsidianSurface(16.dp)
                    .padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(Modifier.weight(1f)) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                    if (n.body.isNotBlank() && n.body != n.title) {
                        Spacer(Modifier.height(2.dp))
                        Text(n.body, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                    }
                }
                IconButton(onClick = { store.removeNote(n.id); refresh++ }) {
                    Icon(Icons.Rounded.DeleteOutline, "Delete note", tint = AdColors.Danger, modifier = Modifier.size(18.dp))
                }
            }
        }

        SectionLabel("Backup & Restore")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Export", { exportLauncher.launch("adrian-workspace.json") }, Modifier.weight(1f), Icons.Rounded.Download)
            OutlineButton("Import", { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.weight(1f), Icons.Rounded.Upload)
        }
        TextButton(onClick = { confirmClear = true }, modifier = Modifier.fillMaxWidth()) {
            Text("Delete all workspace data", color = AdColors.Danger, fontSize = 12.sp)
        }
        if (message.isNotBlank()) Text(message, color = AdColors.Teal, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        Spacer(Modifier.height(14.dp))
    }

    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false },
        containerColor = AdColors.Panel, titleContentColor = AdColors.TextPrimary, textContentColor = AdColors.Muted,
        title = { Text("Delete all workspace data?") },
        text = { Text("Removes every project, task and note on this device.") },
        confirmButton = {
            TextButton(onClick = { store.clearAll(); project = "Inbox"; refresh++; confirmClear = false; message = "Workspace deleted." }) {
                Text("Delete", color = AdColors.Danger)
            }
        },
        dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel", color = AdColors.Muted) } }
    )

    importText?.let { json ->
        fun finish(replace: Boolean) {
            message = runCatching { store.importJson(json, replace) }.getOrElse { it.message ?: "Import failed." }
            importText = null; refresh++
        }
        AlertDialog(
            onDismissRequest = { importText = null },
            containerColor = AdColors.Panel, titleContentColor = AdColors.TextPrimary, textContentColor = AdColors.Muted,
            title = { Text("Import workspace") },
            text = { Text("Merge adds items to what you have. Replace deletes your current workspace first.") },
            confirmButton = {
                Row {
                    TextButton(onClick = { finish(false) }) { Text("Merge", color = AdColors.Teal) }
                    TextButton(onClick = { finish(true) }) { Text("Replace", color = AdColors.Amber) }
                }
            },
            dismissButton = { TextButton(onClick = { importText = null }) { Text("Cancel", color = AdColors.Muted) } }
        )
    }
}

@Composable
private fun DayChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (on) AdColors.Teal.copy(alpha = 0.2f) else AdColors.PanelElevated)
            .border(1.dp, if (on) AdColors.Teal else AdColors.Hairline, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = if (on) AdColors.Teal else AdColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun RoutinesScreen() {
    val ctx = LocalContext.current
    val store = remember { AdrianRoutineStore.get(ctx) }
    var name by remember { mutableStateOf("") }
    var commands by remember { mutableStateOf("study mode") }
    var refresh by remember { mutableIntStateOf(0) }
    var routineStatus by remember { mutableStateOf("") }
    var scheduling by remember { mutableStateOf<AdrianRoutine?>(null) }
    val routines = remember(refresh) { store.all() }
    val schedules = remember(refresh) { RoutineScheduler.all(ctx) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        ScreenHeader("Smart Routines", onBack = { AdrianHub.screen = "modes" })
        Text("Routines run only when you confirm. Calls, messages and payments are blocked for safety.", style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
        Spacer(Modifier.height(10.dp))
        Column(Modifier.fillMaxWidth().obsidianSurface(20.dp).padding(14.dp)) {
            Phase7Input("Routine name", name, { name = it })
            OutlinedTextField(
                value = commands, onValueChange = { commands = it },
                label = { Text("Commands (one per line)") }, modifier = Modifier.fillMaxWidth(), minLines = 2,
                textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
            )
            Spacer(Modifier.height(10.dp))
            GradientButton("Save routine", {
                val steps = commands.lines().map { it.trim() }.filter { it.isNotBlank() }
                if (name.isBlank() || steps.isEmpty()) routineStatus = "Enter a routine name and at least one command."
                else if (steps.any { ActionPolicy.blockedForAutomation(it) }) routineStatus = ActionPolicy.BLOCKED_MESSAGE
                else { store.save(AdrianRoutine(name.trim(), steps)); name = ""; routineStatus = "Routine saved."; refresh++ }
            }, Modifier.fillMaxWidth())
            if (routineStatus.isNotBlank()) Text(routineStatus, color = AdColors.Teal, fontSize = 12.sp, modifier = Modifier.padding(top = 8.dp))
        }
        SectionLabel("Your Routines (${routines.size})")
        routines.forEach { routine ->
            val sched = schedules.firstOrNull { it.routine == routine.name }
            Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).obsidianSurface(18.dp, highlighted = sched != null).padding(14.dp)) {
                Text(routine.name, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                Text(routine.commands.joinToString("  ·  "), style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                if (sched != null) Text("Scheduled: " + RoutineScheduler.describe(sched), style = MaterialTheme.typography.labelSmall, color = AdColors.Mint, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GradientButton("Run", {
                        AdrianHub.updatePending(PendingStep("Run ${routine.name}? Executes ${routine.commands.size} step(s).", "Run routine") { RoutineRunner.run(ctx, routine) })
                    }, Modifier.weight(1f))
                    OutlineButton("Delete", { RoutineScheduler.remove(ctx, routine.name); store.delete(routine.name); refresh++ }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlineButton(if (sched == null) "Schedule" else "Edit schedule", { scheduling = routine }, Modifier.weight(1f))
                    if (sched != null) OutlineButton("Unschedule", { RoutineScheduler.remove(ctx, routine.name); refresh++ }, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    scheduling?.let { routine ->
        val existing = schedules.firstOrNull { it.routine == routine.name }
        var time by remember(routine.name) { mutableStateOf(existing?.let { "%02d:%02d".format(it.hour, it.minute) } ?: "07:30") }
        var days by remember(routine.name) { mutableStateOf(existing?.days ?: emptySet()) }
        var error by remember(routine.name) { mutableStateOf("") }
        val names = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
        AlertDialog(
            onDismissRequest = { scheduling = null },
            containerColor = AdColors.Panel, titleContentColor = AdColors.TextPrimary, textContentColor = AdColors.Muted,
            title = { Text("Schedule “${routine.name}”", fontFamily = DisplayFont) },
            text = {
                Column {
                    Text("ADRIAN posts a notification at this time. Nothing runs until you confirm.", fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = time, onValueChange = { time = it; error = "" },
                        label = { Text("Time (24h, HH:MM)") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth(), textStyle = TextStyle(color = AdColors.TextPrimary, fontSize = 14.sp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        names.forEachIndexed { i, label ->
                            val day = i + 1
                            DayChip(label, day in days) { days = if (day in days) days - day else days + day }
                        }
                    }
                    if (error.isNotBlank()) Text(error, color = AdColors.Amber, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val m = Regex("^(\\d{1,2}):(\\d{2})$").find(time.trim())
                    val h = m?.groupValues?.get(1)?.toInt()
                    val min = m?.groupValues?.get(2)?.toInt()
                    if (h == null || min == null || h > 23 || min > 59) error = "Use 24-hour time like 07:30."
                    else { RoutineScheduler.add(ctx, RoutineSchedule(routine.name, h, min, days)); scheduling = null; refresh++ }
                }) { Text("Save", color = AdColors.Teal) }
            },
            dismissButton = { TextButton(onClick = { scheduling = null }) { Text("Cancel", color = AdColors.Muted) } }
        )
    }
}
