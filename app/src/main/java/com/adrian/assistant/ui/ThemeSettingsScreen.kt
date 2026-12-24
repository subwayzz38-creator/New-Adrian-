package com.adrian.assistant.ui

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.adrian.assistant.core.AdrianHub

@Composable
fun ThemeSettingsScreen() {
    val ctx = LocalContext.current
    val currentTheme = AdrianAppearance.themeId
    val currentAccent = AdrianAppearance.accentId
    val currentCorners = AdrianAppearance.cornerStyle
    val currentDensity = AdrianAppearance.density

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader("Theme & Outlook", onBack = { AdrianHub.screen = "more" })

        // ── Live Preview Card ──
        Column(
            Modifier
                .fillMaxWidth()
                .obsidianSurface(24.dp, highlighted = true)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp * AdrianAppearance.radiusScale))
                        .background(AdColors.Teal.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = AdColors.Teal, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Live Outlook Preview",
                        style = MaterialTheme.typography.titleMedium,
                        color = AdColors.TextPrimary
                    )
                    Text(
                        "${AdrianAppearance.palette.name} · ${currentCorners.replaceFirstChar { it.uppercase() }} corners",
                        style = MaterialTheme.typography.bodySmall,
                        color = AdColors.Muted
                    )
                }
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(AdColors.Teal.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        if (AdColors.IsLight) "LIGHT" else "DARK",
                        style = MaterialTheme.typography.labelSmall,
                        color = AdColors.Teal,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("Primary action", {}, Modifier.weight(1f))
                OutlineButton("Secondary", {}, Modifier.weight(1f))
            }
        }

        // ── Color Themes ──
        SectionLabel("Color Theme")
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdrianPalettes.forEach { pal ->
                val selected = currentTheme == pal.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 64.dp)
                        .obsidianSurface(18.dp, highlighted = selected)
                        .clickable { AdrianAppearance.setTheme(ctx, pal.id) }
                        .testTag("theme_option_${pal.id}")
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Miniature palette swatch preview
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(pal.bg)
                            .border(1.dp, pal.hairline, RoundedCornerShape(10.dp))
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(Modifier.size(16.dp).clip(CircleShape).background(pal.panelElevated).border(0.8.dp, pal.hairline, CircleShape))
                        Box(Modifier.size(16.dp).clip(CircleShape).background(pal.accent))
                        Box(Modifier.size(16.dp).clip(CircleShape).background(pal.secondary))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(pal.name, style = MaterialTheme.typography.titleMedium, color = AdColors.TextPrimary)
                            Spacer(Modifier.width(6.dp))
                            if (pal.isLight) {
                                Text("LIGHT", style = MaterialTheme.typography.labelSmall, color = AdColors.Amber)
                            }
                        }
                        Text(pal.subtitle, style = MaterialTheme.typography.bodySmall, color = AdColors.Muted)
                    }
                    if (selected) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(AdColors.Teal),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = "Selected theme", tint = AdColors.OnAccent, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }

        // ── Accent Override ──
        SectionLabel("Accent Color")
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AccentSwatches.forEach { (id, color) ->
                val selected = currentAccent == id
                val displayColor = if (color == Color.Unspecified) AdrianAppearance.palette.accent else color
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(if (selected) displayColor.copy(alpha = 0.22f) else AdColors.PanelElevated)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) displayColor else AdColors.Hairline,
                            shape = CircleShape
                        )
                        .clickable { AdrianAppearance.setAccent(ctx, id) }
                        .testTag("accent_swatch_$id"),
                    contentAlignment = Alignment.Center
                ) {
                    if (id == "default") {
                        Icon(Icons.Rounded.Palette, contentDescription = "Default theme accent", tint = displayColor, modifier = Modifier.size(20.dp))
                    } else {
                        Box(
                            Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(displayColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = "Selected $id accent", tint = Color(0xFF061312), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Selected accent: ${currentAccent.replaceFirstChar { it.uppercase() }}",
            style = MaterialTheme.typography.bodySmall,
            color = AdColors.Muted
        )

        // ── Card Corners ──
        SectionLabel("Card Shape")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("sharp" to "Sharp", "balanced" to "Balanced", "soft" to "Soft").forEach { (id, label) ->
                Chip(label, currentCorners == id) { AdrianAppearance.setCorners(ctx, id) }
            }
        }

        // ── Layout Density ──
        SectionLabel("Spacing Density")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("compact" to "Compact", "standard" to "Standard", "spacious" to "Spacious").forEach { (id, label) ->
                Chip(label, currentDensity == id) { AdrianAppearance.setDensityMode(ctx, id) }
            }
        }

        Spacer(Modifier.height(6.dp))
        OutlineButton(
            text = "Reset to Obsidian Teal default",
            onClick = {
                AdrianAppearance.setTheme(ctx, "obsidian")
                AdrianAppearance.setAccent(ctx, "default")
                AdrianAppearance.setCorners(ctx, "balanced")
                AdrianAppearance.setDensityMode(ctx, "standard")
            },
            modifier = Modifier.fillMaxWidth().testTag("theme_reset_button"),
            icon = Icons.Rounded.RestartAlt
        )
        Spacer(Modifier.height(20.dp))
    }
}
