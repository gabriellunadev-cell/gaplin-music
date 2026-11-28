package com.gaplin.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Shared colors for a calm, high-contrast media-player interface. */
internal object GaplinPalette {
    val Background = Color(0xFF070B18)
    val Navigation = Color(0xFF0B1223)
    val Surface = Color(0xFF111C32)
    val SurfaceRaised = Color(0xFF192943)
    val SurfaceHigh = Color(0xFF213451)
    val Outline = Color(0xFF293B59)
    val OutlineSoft = Color(0xFF1C2A43)

    val Primary = Color(0xFF9878FF)
    val PrimaryDeep = Color(0xFF6847C5)
    val PrimarySoft = Color(0xFFC8B9FF)
    val Secondary = Color(0xFF5BC6D7)

    val TextPrimary = Color(0xFFF5F7FC)
    val TextSecondary = Color(0xFF9AA9C2)
    val TextSubtle = Color(0xFF71819D)

    val Positive = Color(0xFF57D6A5)
    val Warning = Color(0xFFF4C46B)
    val Danger = Color(0xFFF17DA4)
}

internal object GaplinCorners {
    val Card = RoundedCornerShape(20.dp)
    val CardLarge = RoundedCornerShape(24.dp)
    val Control = RoundedCornerShape(14.dp)
    val Small = RoundedCornerShape(11.dp)
}

@Composable
internal fun GaplinEyebrow(
    text: String,
    modifier: Modifier = Modifier,
    tint: Color = GaplinPalette.PrimarySoft
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = tint,
        fontSize = 10.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.45.sp
    )
}

@Composable
internal fun GaplinStatusPill(
    text: String,
    tint: Color = GaplinPalette.Positive,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.10f))
            .border(1.dp, tint.copy(alpha = 0.24f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Spacer(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(tint)
        )
        Spacer(Modifier.width(7.dp))
        Text(text, color = tint, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}
