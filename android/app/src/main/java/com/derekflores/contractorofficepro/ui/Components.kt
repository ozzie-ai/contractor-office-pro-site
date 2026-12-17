package com.derekflores.contractorofficepro.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

/** The big, high-emphasis button used for main actions (olive pill, label in onAccent so it reads in dark mode). */
@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null,
              enabled: Boolean = true, minHeight: Dp = 58.dp, tag: String? = null) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.fillMaxWidth().heightIn(min = minHeight).let { if (tag != null) it.testTag(tag) else it },
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(containerColor = Theme.colors.accent, contentColor = Theme.colors.onAccent),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
    }
}

/** A big tap-to-pick pill (answers, quick picks, leftovers). */
@Composable
fun ChoicePill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
               leading: ImageVector? = null, tag: String? = null) {
    val colors = Theme.colors
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .background(if (selected) colors.accent else colors.accentSoft)
            .border(BorderStroke(1.dp, if (selected) Color.Transparent else colors.border), CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp)
            .let { if (tag != null) it.testTag(tag) else it },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            Icon(leading, null, tint = if (selected) colors.onAccent else colors.accent, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (selected) colors.onAccent else Color.Unspecified)
    }
}

/** "● Label" status pill. */
@Composable
fun Pill(text: String, color: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(CircleShape).background(Theme.colors.surface).border(1.dp, Theme.colors.border, CircleShape)
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = color, modifier = Modifier.size(12.dp))
        else Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

/** Rounded surface card with a hairline border. */
@Composable
fun Card(modifier: Modifier = Modifier, highlighted: Boolean = false, onClick: (() -> Unit)? = null,
         content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Theme.colors.surface,
        border = BorderStroke(1.dp, if (highlighted) Theme.colors.accent.copy(alpha = 0.5f) else Theme.colors.border),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

private val usd = NumberFormat.getCurrencyInstance(Locale.US)
fun money(amount: BigDecimal): String = usd.format(amount)

@Composable
fun MoneyText(amount: BigDecimal, size: Int = 16, weight: FontWeight = FontWeight.Normal, tag: String? = null) {
    Text(money(amount), fontSize = size.sp, fontWeight = weight, fontFamily = FontFamily.Monospace,
         modifier = if (tag != null) Modifier.testTag(tag) else Modifier)
}

/** Soft shimmering overlay while the AI works (the iPhone's AIGlow). */
@Composable
fun AiGlow() {
    val transition = rememberInfiniteTransition(label = "glow")
    val phase by transition.animateFloat(0.25f, 0.6f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "alpha")
    Box(
        Modifier.fillMaxSize().alpha(phase).background(
            Brush.verticalGradient(listOf(Theme.colors.violet.copy(alpha = 0.35f), Color.Transparent, Theme.colors.accent.copy(alpha = 0.35f)))
        )
    )
}

@Composable
fun SectionHeader(text: String) {
    Text(text.uppercase(), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Theme.colors.muted,
         modifier = Modifier.padding(start = 4.dp, top = 8.dp))
}
