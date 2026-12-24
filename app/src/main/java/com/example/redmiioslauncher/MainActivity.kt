package com.example.redmiioslauncher

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LaunchApp(val label: String, val packageName: String, val icon: Drawable)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        window.navigationBarColor = android.graphics.Color.rgb(13, 17, 31)
        setContent { NovaLauncher() }
    }
}

@Composable
private fun NovaLauncher() {
    val context = LocalContext.current
    val pm = context.packageManager
    var drawerOpen by remember { mutableStateOf(false) }
    var controlOpen by remember { mutableStateOf(false) }
    var lockPreview by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var apps by remember { mutableStateOf(emptyList<LaunchApp>()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    LaunchedEffect(Unit) {
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        apps = pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val activity = info.activityInfo ?: return@mapNotNull null
                LaunchApp(info.loadLabel(pm).toString(), activity.packageName, info.loadIcon(pm))
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase(Locale.getDefault()) }
    }

    val background = Brush.linearGradient(
        listOf(Color(0xFF101629), Color(0xFF253B61), Color(0xFF493C70), Color(0xFF11182B))
    )

    Box(
        Modifier.fillMaxSize().background(background)
            .pointerInput(drawerOpen, controlOpen, lockPreview) {
                var drag = 0f
                detectVerticalDragGestures(
                    onVerticalDrag = { _, amount -> drag += amount },
                    onDragEnd = {
                        if (!lockPreview && drag < -70) drawerOpen = true
                        if (drag > 70) {
                            if (lockPreview) lockPreview = false
                            drawerOpen = false
                            controlOpen = false
                        }
                        drag = 0f
                    }
                )
            }
    ) {
        if (lockPreview) {
            LockScreenPreview(now = now, onContinue = { lockPreview = false })
        } else {
            HomeScreen(
                now = now,
                apps = apps,
                onOpenDrawer = { drawerOpen = true },
                onOpenControl = { controlOpen = true },
                onLockPreview = { lockPreview = true }
            )
        }

        AnimatedVisibility(
            visible = drawerOpen && !lockPreview,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xF20D1422),
                shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
            ) {
                Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("App Library", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.SemiBold)
                            Text("Your apps, beautifully organized", color = Color.White.copy(.62f), fontSize = 12.sp)
                        }
                        IconButton(onClick = { drawerOpen = false }) {
                            Icon(Icons.Default.Close, null, tint = Color.White)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("Search apps") },
                        leadingIcon = { Icon(Icons.Default.Search, null) },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    if (apps.isEmpty()) {
                        Text("No launchable apps found yet.", color = Color.White)
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            contentPadding = PaddingValues(bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            items(apps.filter { it.label.contains(search, true) }) { app ->
                                AppTile(app) { launchPackage(context, app.packageName) }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = controlOpen && !lockPreview,
            enter = fadeIn() + slideInVertically { -it / 2 },
            exit = fadeOut() + slideOutVertically { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            ControlCentre(onClose = { controlOpen = false })
        }
    }
}

@Composable
private fun HomeScreen(
    now: Long,
    apps: List<LaunchApp>,
    onOpenDrawer: () -> Unit,
    onOpenControl: () -> Unit,
    onLockPreview: () -> Unit
) {
    val context = LocalContext.current
    val time = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(now))
    val date = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))
    val batteryIntent = remember {
        @Suppress("DEPRECATION")
        context.registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }
    val batteryLevel = remember(batteryIntent) {
        val level = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100) ?: 100
        if (level >= 0 && scale > 0) (level * 100 / scale) else -1
    }
    val dockHints = listOf("Phone", "Messages", "Chrome", "Camera")
    val dockIcons = listOf(Icons.Default.Call, Icons.Default.Message, Icons.Default.Public, Icons.Default.CameraAlt)

    Box(Modifier.fillMaxSize().background(
        Brush.linearGradient(listOf(Color(0xFF17110F), Color(0xFF49372C), Color(0xFF806348), Color(0xFF241B1B)))
    )) {
        // Soft decorative light blooms give the wallpaper a layered, glass-like atmosphere.
        Box(Modifier.align(Alignment.TopEnd).size(260.dp).offset(x = 100.dp, y = 80.dp)
            .clip(CircleShape).background(Color(0x55D9B58A)))
        Column(
            Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("NOVA HOME", color = Color.White.copy(.72f), fontSize = 11.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    Text("Your space. Your style.", color = Color.White.copy(.55f), fontSize = 11.sp)
                }
                IconButton(onClick = onOpenControl) {
                    Icon(Icons.Default.Tune, "Control Centre", tint = Color.White)
                }
            }
            Spacer(Modifier.height(24.dp))
            Text(date, color = Color.White.copy(.82f), fontSize = 16.sp, fontWeight = FontWeight.Medium)
            Text(time, color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.ExtraLight,
                letterSpacing = (-3).sp)
            Text("A LITTLE MORE FUTURE", color = Color.White.copy(.52f), fontSize = 9.sp,
                letterSpacing = 3.sp)
            Spacer(Modifier.height(25.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1.35f).height(142.dp).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(Color(0x66F3D9B8), Color(0x33FFFFFF))))
                    .padding(17.dp), verticalArrangement = Arrangement.SpaceBetween) {
                    Icon(Icons.Default.CalendarMonth, null, tint = Color.White, modifier = Modifier.size(25.dp))
                    Column {
                        Text(SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(now)).uppercase(),
                            color = Color.White.copy(.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(SimpleDateFormat("d", Locale.getDefault()).format(Date(now)),
                            color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Light)
                        Text(SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(Date(now)),
                            color = Color.White.copy(.82f), fontSize = 11.sp)
                    }
                }
                Column(Modifier.weight(1f).height(142.dp).clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(.13f)).padding(17.dp),
                    verticalArrangement = Arrangement.SpaceBetween) {
                    Icon(Icons.Default.BatteryFull, null, tint = Color(0xFFB8E6B1), modifier = Modifier.size(25.dp))
                    Column {
                        Text("BATTERY", color = Color.White.copy(.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Text(if (batteryLevel >= 0) "$batteryLevel%" else "--",
                            color = Color.White, fontSize = 31.sp, fontWeight = FontWeight.Light)
                        Text("Device power", color = Color.White.copy(.75f), fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(13.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(23.dp))
                .background(Color.White.copy(.11f)).padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(39.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(.14f)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.Cloud, null, tint = Color.White)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("WEATHER", color = Color.White.copy(.65f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("Weather card · provider not connected", color = Color.White, fontSize = 11.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.Default.ChevronRight, null, tint = Color.White.copy(.7f))
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Favourites", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenDrawer) { Text("See all", color = Color.White.copy(.75f), fontSize = 11.sp) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                apps.take(4).forEach { app ->
                    Column(Modifier.weight(1f).clickable { launchPackage(context, app.packageName) },
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(bitmap = app.icon.toBitmap().asImageBitmap(), contentDescription = app.label,
                            modifier = Modifier.size(49.dp).clip(RoundedCornerShape(16.dp)))
                        Spacer(Modifier.height(5.dp))
                        Text(app.label, color = Color.White.copy(.9f), fontSize = 9.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(29.dp))
                .background(Color.White.copy(.15f)).padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                dockHints.forEachIndexed { index, label ->
                    DockItem(label, dockIcons[index]) { launchByName(apps, label, context) }
                }
            }
            Spacer(Modifier.height(5.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpenDrawer) {
                    Icon(Icons.Default.Apps, null, tint = Color.White)
                    Text(" App Library", color = Color.White, fontSize = 11.sp)
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onLockPreview) {
                    Icon(Icons.Default.Lock, "Lock screen preview", tint = Color.White)
                }
                Text("Swipe up for apps", color = Color.White.copy(.58f), fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun LockScreenPreview(now: Long, onContinue: () -> Unit) {
    val time = SimpleDateFormat("h:mm", Locale.getDefault()).format(Date(now))
    val date = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now))
    val pulse by animateFloatAsState(targetValue = if (now / 1000 % 2L == 0L) .92f else 1f, label = "clockPulse")
    Column(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFF10172D), Color(0xFF354F78), Color(0xFF17172F)))
        ).padding(horizontal = 26.dp, vertical = 34.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(62.dp))
        Text(date.uppercase(Locale.getDefault()), color = Color.White.copy(.82f), fontSize = 13.sp, letterSpacing = 2.sp)
        Text(time, color = Color.White, fontSize = 82.sp * pulse, fontWeight = FontWeight.ExtraLight)
        Text("NOVA • FUTURE IN MOTION", color = Color.White.copy(.58f), fontSize = 10.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(34.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            LockInfoCard("WEATHER", "Your local forecast", Icons.Default.Cloud, Modifier.weight(1f))
            LockInfoCard("ACTIVITY", "Your day at a glance", Icons.Default.Bolt, Modifier.weight(1f))
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            LockShortcut(Icons.Default.FlashlightOn, "Flashlight preview")
            LockShortcut(Icons.Default.CameraAlt, "Camera shortcut preview")
        }
        Spacer(Modifier.height(28.dp))
        Text("This is a Nova lock-screen preview. Your Android lock security stays active.", color = Color.White.copy(.65f), fontSize = 11.sp)
        Spacer(Modifier.height(12.dp))
        Button(onClick = onContinue, colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(.2f)), shape = RoundedCornerShape(22.dp)) {
            Text("Return to Home", color = Color.White)
        }
        Text("Swipe down to return", color = Color.White.copy(.55f), fontSize = 11.sp)
    }
}

@Composable
private fun LockInfoCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.14f)).padding(15.dp)) {
        Icon(icon, null, tint = Color.White)
        Spacer(Modifier.height(12.dp))
        Text(title, color = Color.White.copy(.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color.White, fontSize = 12.sp)
    }
}

@Composable
private fun LockShortcut(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(54.dp).clip(CircleShape).background(Color.White.copy(.17f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White)
        }
        Spacer(Modifier.height(5.dp))
        Text(label, color = Color.White.copy(.65f), fontSize = 9.sp)
    }
}

@Composable
private fun GlanceCard(title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.13f)).padding(15.dp)) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(23.dp))
        Spacer(Modifier.height(10.dp))
        Text(title, color = Color.White.copy(.7f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Color.White, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DockItem(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Box(Modifier.size(53.dp).clip(RoundedCornerShape(17.dp)).background(Color.White.copy(.19f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(27.dp))
        }
        Spacer(Modifier.height(4.dp))
        Text(label, color = Color.White, fontSize = 9.sp)
    }
}

@Composable
private fun AppTile(app: LaunchApp, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onClick() }) {
        Image(
            bitmap = app.icon.toBitmap().asImageBitmap(),
            contentDescription = app.label,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(15.dp))
        )
        Spacer(Modifier.height(5.dp))
        Text(app.label, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun Drawable.toBitmap(): Bitmap {
    val bitmap = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    setBounds(0, 0, canvas.width, canvas.height)
    draw(canvas)
    return bitmap
}

@Composable
private fun ControlCentre(onClose: () -> Unit) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxWidth().padding(12.dp).clip(RoundedCornerShape(28.dp))
            .background(Color(0xF21A2436)).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Control Centre", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Text("Quick access", color = Color.White.copy(.6f), fontSize = 12.sp)
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, null, tint = Color.White) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ControlTile("Internet", Icons.Default.Wifi, Modifier.weight(1f)) { openSettings(context, "android.settings.panel.action.INTERNET_CONNECTIVITY") }
            ControlTile("Bluetooth", Icons.Default.Bluetooth, Modifier.weight(1f)) { openSettings(context, "android.settings.panel.action.BLUETOOTH") }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ControlTile("Display", Icons.Default.Brightness6, Modifier.weight(1f)) { openSettings(context, android.provider.Settings.ACTION_DISPLAY_SETTINGS) }
            ControlTile("Sound", Icons.Default.VolumeUp, Modifier.weight(1f)) { openSettings(context, android.provider.Settings.ACTION_SOUND_SETTINGS) }
        }
        Spacer(Modifier.height(12.dp))
        Text("Android keeps control of protected system settings. These tiles open the corresponding system controls.", color = Color.White.copy(.68f), fontSize = 11.sp)
    }
}

@Composable
private fun ControlTile(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier.height(82.dp).clip(RoundedCornerShape(20.dp)).background(Color.White.copy(.13f))
            .clickable { onClick() }.padding(13.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, null, tint = Color.White)
        Text(label)
    }
}

private fun openSettings(context: Context, action: String) {
    try {
        context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

private fun launchPackage(context: Context, packageName: String) {
    context.packageManager.getLaunchIntentForPackage(packageName)?.let(context::startActivity)
}

private fun launchByName(apps: List<LaunchApp>, hint: String, context: Context) {
    val match = apps.firstOrNull { it.label.contains(hint, true) || it.packageName.contains(hint, true) }
    if (match != null) launchPackage(context, match.packageName)
}
