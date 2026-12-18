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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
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
    val TextSubtle = Color(0xFF8296B4)

    val Positive = Color(0xFF57D6A5)
    val Warning = Color(0xFFF4C46B)
    val Danger = Color(0xFFF17DA4)

    // Aurora — tons futuristas (ciano → violeta → rosa) da nova identidade visual.
    // Os três já apareciam na moldura da capa do player; agora são o gradiente assinatura do app.
    val AuroraCyan = Color(0xFF3DE5FF)
    val AuroraViolet = Color(0xFF8A62FF)
    val AuroraPink = Color(0xFFFF62B8)

    // Vidro fosco — véu branco translúcido sobre superfícies escuras (mini player, navegação, chips).
    val GlassSurface = Color(0x14FFFFFF)
    val GlassBorder = Color(0x1FFFFFFF)
    // Barra de navegação 90% opaca: o conteúdo rola por baixo e o vidro aparece.
    val NavigationGlass = Color(0xE60B1223)
}

/** Gradientes da identidade "Aurora" do Gaplin. */
internal object GaplinGradients {
    /** Gradiente assinatura: ciano → violeta → rosa. */
    val Aurora = listOf(
        GaplinPalette.AuroraCyan,
        GaplinPalette.AuroraViolet,
        GaplinPalette.AuroraPink
    )

    fun auroraBrush(): Brush = Brush.linearGradient(Aurora)

    /** Fundo do player em tela cheia: azul-violeta profundo com brilho aurora. */
    fun playerBackground(): Brush = Brush.verticalGradient(
        listOf(Color(0xFF1D2C55), Color(0xFF2A1D55), Color(0xFF0D1230), Color(0xFF050812))
    )

    /** Fundo do player tingido com as cores da capa: cor dominante escurecida
     *  no topo, brilho da capa no meio e azul profundo embaixo. */
    fun playerBackgroundFromCover(colors: CoverColors): Brush {
        val mid = Color(colors.dominant.red * 0.55f, colors.dominant.green * 0.55f, colors.dominant.blue * 0.55f)
        return Brush.verticalGradient(
            listOf(colors.deep, mid, Color(0xFF2A1D55), Color(0xFF050812))
        )
    }

    /** Cartões de destaque (busca/Downloads): azul profundo com violeta. */
    fun heroCard(): Brush = Brush.linearGradient(
        listOf(Color(0xFF1E3059), Color(0xFF2C2152), Color(0xFF121B30))
    )
}

/** Cores extraídas da capa da faixa atual (item 19, 1.4.43). */
internal data class CoverColors(
    val dominant: Color,
    val vibrant: Color,
    val deep: Color
) {
    companion object {
        fun defaultAurora() = CoverColors(
            dominant = GaplinPalette.AuroraViolet,
            vibrant = GaplinPalette.AuroraCyan,
            deep = Color(0xFF0D1230)
        )
    }
}

/** Extrai as cores da capa sem depender de biblioteca externa (sem Palette):
 *  amostra uma versão 32×32 do bitmap e separa a cor média (dominante) da
 *  cor mais saturada (vibrante). Roda em Dispatchers.IO, nunca na UI. */
internal fun extractCoverColors(bitmap: ImageBitmap): CoverColors {
    val scaled = Bitmap.createScaledBitmap(bitmap.asAndroidBitmap(), 32, 32, true)
    val pixels = IntArray(32 * 32)
    scaled.getPixels(pixels, 0, 32, 0, 0, 32, 32)
    var rSum = 0L
    var gSum = 0L
    var bSum = 0L
    var count = 0
    var bestSat = -1f
    var vr = 0
    var vg = 0
    var vb = 0
    val hsv = FloatArray(3)
    for (pixel in pixels) {
        if (AndroidColor.alpha(pixel) < 128) continue
        val r = AndroidColor.red(pixel)
        val g = AndroidColor.green(pixel)
        val b = AndroidColor.blue(pixel)
        rSum += r
        gSum += g
        bSum += b
        count++
        AndroidColor.colorToHSV(pixel, hsv)
        if (hsv[1] > bestSat && hsv[2] > 0.35f) {
            bestSat = hsv[1]
            vr = r
            vg = g
            vb = b
        }
    }
    if (count == 0) return CoverColors.defaultAurora()
    val dominant = Color((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    val vibrant = if (bestSat > 0.25f) Color(vr, vg, vb) else dominant
    val deep = Color(dominant.red * 0.28f, dominant.green * 0.28f, dominant.blue * 0.28f)
    return CoverColors(dominant, vibrant, deep)
}

/** Superfície de vidro fosco: véu translúcido + borda clara, por cima do conteúdo. */
internal fun Modifier.gaplinGlass(shape: Shape = GaplinCorners.Control): Modifier =
    this
        .clip(shape)
        .background(GaplinPalette.GlassSurface)
        .border(1.dp, GaplinPalette.GlassBorder, shape)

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
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.45.sp
    )
}

/** Título com gradiente aurora — usar com parcimônia (marca e títulos de seção). */
@Composable
internal fun GaplinGradientTitle(
    text: String,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 20.sp,
    fontWeight: FontWeight = FontWeight.Bold,
    lineHeight: TextUnit = TextUnit.Unspecified
) {
    Text(
        text = text,
        modifier = modifier,
        style = TextStyle(
            brush = Brush.linearGradient(GaplinGradients.Aurora),
            fontSize = fontSize,
            fontWeight = fontWeight,
            lineHeight = lineHeight
        )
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
        Text(text, color = tint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
