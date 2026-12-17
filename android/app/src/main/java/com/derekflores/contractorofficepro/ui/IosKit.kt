package com.derekflores.contractorofficepro.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.derekflores.contractorofficepro.R

// iPhone-style building blocks so the Android app looks like the iOS one: large titles, grouped rounded lists,
// round glassy nav buttons, an iOS segmented control, a floating pill tab bar and sheet headers with Cancel/Save.

/** "Jobs"-style large title with optional round actions on the right (like the iOS navigation bar). */
@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End, content = actions)
        Text(title, fontSize = 34.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.6).sp,
             modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp))
    }
}

/** Inline nav bar: round back button, centered title, round/pill actions. */
@Composable
fun NavBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    Box(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 12.dp)) {
        if (onBack != null) CircleButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.quick_back), onBack,
                                         Modifier.align(Alignment.CenterStart))
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
             textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(horizontal = 64.dp))
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(8.dp), content = actions)
    }
}

/** 44 dp round "glass" button (iOS 26 toolbar style). */
@Composable
fun CircleButton(icon: ImageVector, label: String?, onClick: () -> Unit, modifier: Modifier = Modifier, tag: String? = null) {
    Surface(onClick = onClick, shape = CircleShape, color = Theme.colors.surface, border = BorderStroke(1.dp, Theme.colors.border),
            shadowElevation = 2.dp, modifier = modifier.size(44.dp).let { if (tag != null) it.testTag(tag) else it }) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, label, tint = Theme.colors.accent, modifier = Modifier.size(26.dp)) }
    }
}

/** Text action in a capsule ("Edit", "Cancel", "Save"). */
@Composable
fun PillButton(text: String, onClick: () -> Unit, enabled: Boolean = true, prominent: Boolean = false, tag: String? = null) {
    val c = Theme.colors
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape,
            color = if (prominent && enabled) c.accent else c.surface,
            border = if (prominent && enabled) null else BorderStroke(1.dp, c.border), shadowElevation = 2.dp,
            modifier = Modifier.heightIn(min = 40.dp).let { if (tag != null) it.testTag(tag) else it }) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                 color = when { !enabled -> c.muted; prominent -> c.onAccent; else -> c.accent })
        }
    }
}

/** Sheet header like an iOS sheet's nav bar: Cancel ··· Title ··· Save. */
@Composable
fun SheetHeader(title: String, onCancel: () -> Unit, saveLabel: String? = null, canSave: Boolean = true, onSave: () -> Unit = {}) {
    Box(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp)) {
        Box(Modifier.align(Alignment.CenterStart)) { PillButton(stringResource(R.string.common_cancel), onCancel) }
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
             modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp))
        if (saveLabel != null) Box(Modifier.align(Alignment.CenterEnd)) {
            PillButton(saveLabel, onSave, enabled = canSave, prominent = true, tag = "sheet-save")
        }
    }
}

/** An inset-grouped section: small header, rounded card of rows separated by hairlines, optional footer. */
@Composable
fun Grouped(header: String? = null, footer: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth()) {
        if (header != null) Text(header.uppercase(), fontSize = 13.sp, color = Theme.colors.muted, letterSpacing = 0.2.sp,
                                 modifier = Modifier.padding(start = 20.dp, bottom = 6.dp, top = 6.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = Theme.colors.surface, border = BorderStroke(1.dp, Theme.colors.border),
                modifier = Modifier.fillMaxWidth()) {
            Column(content = content)
        }
        if (footer != null) Text(footer, fontSize = 13.sp, color = Theme.colors.muted,
                                 modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp))
    }
}

@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(start = 16.dp), thickness = 0.5.dp, color = Theme.colors.border)

/** A tappable list row with an optional chevron (iOS NavigationLink look). */
@Composable
fun ListRow(onClick: (() -> Unit)? = null, chevron: Boolean = onClick != null, tag: String? = null, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
            .let { if (tag != null) it.testTag(tag) else it }
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, content = content)
        if (chevron) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Theme.colors.muted.copy(alpha = 0.6f))
    }
}

/** "Label ........ value" row. */
@Composable
fun LabeledRow(label: String, value: String?, onClick: (() -> Unit)? = null) {
    ListRow(onClick) {
        Text(label, Modifier.weight(1f), fontSize = 17.sp)
        Text(value?.takeIf { it.isNotBlank() } ?: "—", color = Theme.colors.muted, fontSize = 17.sp, textAlign = TextAlign.End)
    }
}

/** iOS segmented control: capsule track, white sliding pill. */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, tag: String? = null) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(12.dp)).background(Theme.colors.border.copy(alpha = 0.7f))
            .padding(3.dp).let { if (tag != null) it.testTag(tag) else it },
    ) {
        options.forEachIndexed { i, label ->
            val isOn = i == selected
            val bg by animateColorAsState(if (isOn) Theme.colors.surface else Color.Transparent, label = "seg")
            Box(
                Modifier.weight(1f).heightIn(min = 34.dp).let { if (isOn) it.shadow(1.dp, RoundedCornerShape(9.dp)) else it }
                    .clip(RoundedCornerShape(9.dp)).background(bg)
                    .clickable(role = Role.Tab) { if (!isOn) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) } },
                contentAlignment = Alignment.Center,
            ) { Text(label, fontSize = 15.sp, fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Medium) }
        }
    }
}

data class TabItem(val label: String, val icon: ImageVector, val tag: String)

/** iOS 26-style floating capsule tab bar. */
@Composable
fun FloatingTabBar(items: List<TabItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Surface(shape = CircleShape, color = Theme.colors.surface.copy(alpha = 0.97f), border = BorderStroke(1.dp, Theme.colors.border),
            shadowElevation = 10.dp, modifier = modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 8.dp).fillMaxWidth()) {
        Row(Modifier.padding(5.dp)) {
            items.forEachIndexed { i, item ->
                val isOn = i == selected
                val bg by animateColorAsState(if (isOn) Theme.colors.accentSoft else Color.Transparent, label = "tab")
                Column(
                    Modifier.weight(1f).clip(CircleShape).background(bg)
                        .clickable(role = Role.Tab) { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(i) }
                        .padding(vertical = 7.dp).testTag(item.tag),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(item.icon, null, tint = if (isOn) Theme.colors.accent else Theme.colors.muted, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.height(2.dp))
                    Text(item.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = if (isOn) Theme.colors.accent else Theme.colors.muted)
                }
            }
        }
    }
}

/** Empty state like ContentUnavailableView. */
@Composable
fun EmptyState(icon: ImageVector, title: String, message: String? = null, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(icon, null, tint = Theme.colors.muted, modifier = Modifier.size(44.dp))
        Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        if (message != null) Text(message, color = Theme.colors.muted, textAlign = TextAlign.Center)
        action?.invoke()
    }
}

/** Small "ES" badge for Spanish-speaking clients. */
@Composable
fun LanguageBadge() {
    Box(Modifier.border(1.dp, Theme.colors.border, CircleShape).padding(horizontal = 7.dp, vertical = 2.dp)) {
        Text("ES", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
    }
}

@Composable
fun Spacer16() = Spacer(Modifier.width(16.dp))


/** Sheets and dialogs are separate windows: re-expose test tags there for UI automation. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.automationTags(): Modifier = this.then(Modifier.semantics { testTagsAsResourceId = true })
