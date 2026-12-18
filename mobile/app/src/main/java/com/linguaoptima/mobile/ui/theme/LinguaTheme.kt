/**
 * @file LinguaTheme.kt
 * @brief Material 3 Jetpack Compose theme palette and reusable UI badge/card components aligned with shared CEFR colors.
 */
package com.linguaoptima.mobile.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.linguaoptima.client.model.enums.CefrLevel

object LinguaColors {
    val Indigo = Color(0xFF4F46E5)
    val IndigoSoft = Color(0xFFEEF2FF)
    val SlateDark = Color(0xFF0F172A)
    val SlateMuted = Color(0xFF64748B)
    val SurfaceBg = Color(0xFFF8FAFC)
    val CardBorder = Color(0xFFE2E8F0)
    val Emerald = Color(0xFF059669)
    val EmeraldSoft = Color(0xFFECFDF5)
    val Amber = Color(0xFFD97706)
    val AmberSoft = Color(0xFFFFFBEB)
    val Rose = Color(0xFFE11D48)
    val RoseSoft = Color(0xFFFFF1F2)
}

private val LightPalette = lightColorScheme(
    primary = LinguaColors.Indigo,
    onPrimary = Color.White,
    secondary = LinguaColors.Emerald,
    onSecondary = Color.White,
    background = LinguaColors.SurfaceBg,
    surface = Color.White,
    onBackground = LinguaColors.SlateDark,
    onSurface = LinguaColors.SlateDark,
    error = LinguaColors.Rose
)

/**
 * @brief Root Material 3 theme wrapper matching Lingua Optima academic indigo design tokens.
 */
@Composable
fun LinguaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightPalette,
        content = content
    )
}

/**
 * @brief Renders a CEFR proficiency pill using exact ARGB colors defined in shared-client CefrLevel enum.
 */
@Composable
fun CefrBadge(level: CefrLevel?, modifier: Modifier = Modifier) {
    val resolved = level ?: CefrLevel.B1
    val shape = RoundedCornerShape(8.dp)
    Text(
        text = "${resolved.name} · ${resolved.title}",
        color = Color(resolved.badgeFgArgb),
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = modifier
            .clip(shape)
            .background(Color(resolved.badgeBgArgb))
            .border(1.dp, Color(resolved.badgeBorderArgb), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    )
}

/**
 * @brief Renders a standardized bordered white card container with internal padding.
 */
@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, LinguaColors.CardBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}
