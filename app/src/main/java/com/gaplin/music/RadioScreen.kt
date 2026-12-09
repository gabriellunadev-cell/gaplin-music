package com.gaplin.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Rádio Online (1.4.45, bloco 3): busca por nome + lista de estações do
 * Brasil (diretório Radio Browser, com lista curada de reserva quando a API
 * não responde) + favoritas persistidas em DataStore.
 *
 * Tocar usa o player existente: [onPlay] recebe a estação e a MainActivity
 * converte em [AudioTrack] e chama `playAudio` — o mini player e o player
 * em tela cheia passam a mostrar a rádio ao vivo.
 *
 * Tela autocontida (não reusa os `private fun`s da MainActivity, que são
 * privados daquele arquivo): cabeçalho, busca e cartão de estação seguem o
 * mesmo visual Aurora dos demais.
 */
@Composable
fun RadioScreen(
    query: String,
    onQueryChange: (String) -> Unit,
    stations: List<RadioStation>,
    favorites: List<RadioStation>,
    isLoading: Boolean,
    errorMessage: String?,
    source: RadioSource,
    favoriteUrls: Set<String>,
    currentStreamUrl: String?,
    playing: Boolean,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val showingSearch = query.isNotBlank()
    val favoriteSection = if (showingSearch) emptyList() else favorites
    val mainList = if (showingSearch) {
        stations
    } else {
        stations.filterNot { it.streamUrl in favoriteUrls }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
            }
            Text(
                "Rádio Online",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            GaplinStatusPill(
                text = if (source == RadioSource.API) "Radio Browser" else "Lista de reserva",
                tint = if (source == RadioSource.API) GaplinPalette.Positive else GaplinPalette.Warning
            )
        }
        Spacer(Modifier.height(8.dp))
        RadioSearchBox(query, onQueryChange)
        if (errorMessage != null) {
            Row(
                Modifier.fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(GaplinCorners.Control)
                    .background(GaplinPalette.Warning.copy(alpha = .12f))
                    .border(1.dp, GaplinPalette.Warning.copy(alpha = .35f), GaplinCorners.Control)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    errorMessage,
                    color = GaplinPalette.Warning,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = onRetry) {
                    Icon(Icons.Default.Refresh, "Tentar novamente", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Tentar de novo", fontSize = 12.sp)
                }
            }
        }
        if (isLoading && stations.isEmpty() && favorites.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = GaplinPalette.PrimarySoft)
                    Spacer(Modifier.height(12.dp))
                    Text("Buscando rádios do Brasil…", color = GaplinPalette.TextSecondary, fontSize = 13.sp)
                }
            }
            return
        }
        if (!showingSearch && favoriteSection.isEmpty() && mainList.isEmpty() && !isLoading) {
            Column(
                Modifier.fillMaxSize().padding(vertical = 28.dp, horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(21.dp))
                        .background(GaplinPalette.Primary.copy(alpha = .13f))
                        .border(1.dp, GaplinPalette.Primary.copy(alpha = .22f), RoundedCornerShape(21.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Radio, "Rádio", tint = GaplinPalette.PrimarySoft, modifier = Modifier.size(30.dp))
                }
                Spacer(Modifier.height(13.dp))
                Text("Nenhuma rádio por aqui", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                Spacer(Modifier.height(5.dp))
                Text(
                    "Não encontramos estações no momento. Verifique a conexão e toque em \"Tentar de novo\".",
                    color = GaplinPalette.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    textAlign = TextAlign.Center
                )
            }
            return
        }
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            if (favoriteSection.isNotEmpty()) {
                item {
                    Text(
                        "FAVORITAS",
                        color = GaplinPalette.PrimarySoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(favoriteSection, key = { it.streamUrl }) { station ->
                    RadioStationRow(
                        station = station,
                        isFavorite = true,
                        isCurrent = station.streamUrl == currentStreamUrl,
                        playing = playing,
                        onPlay = { onPlay(station) },
                        onToggleFavorite = { onToggleFavorite(station) }
                    )
                }
            }
            if (mainList.isNotEmpty()) {
                item {
                    Text(
                        if (showingSearch) "RESULTADOS" else "ESTAÇÕES DO BRASIL",
                        color = GaplinPalette.PrimarySoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(mainList, key = { it.streamUrl }) { station ->
                    RadioStationRow(
                        station = station,
                        isFavorite = station.streamUrl in favoriteUrls,
                        isCurrent = station.streamUrl == currentStreamUrl,
                        playing = playing,
                        onPlay = { onPlay(station) },
                        onToggleFavorite = { onToggleFavorite(station) }
                    )
                }
            }
            if (showingSearch && mainList.isEmpty() && !isLoading) {
                item {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Nada por aqui",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "Nenhuma rádio brasileira corresponde a \"$query\". Tente outro nome.",
                            color = GaplinPalette.TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            if (isLoading && (stations.isNotEmpty() || favorites.isNotEmpty())) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            color = GaplinPalette.PrimarySoft,
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Atualizando…", color = GaplinPalette.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadioSearchBox(value: String, onChange: (String) -> Unit) {
    val shape = RoundedCornerShape(15.dp)
    Box(
        Modifier.fillMaxWidth()
            .padding(bottom = 8.dp)
            .clip(shape)
            .background(GaplinPalette.Surface)
            .border(1.dp, GaplinPalette.Outline, shape)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            placeholder = { Text("Buscar rádio por nome…", color = GaplinPalette.TextSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, "Buscar", tint = GaplinPalette.PrimarySoft) },
            singleLine = true,
            shape = shape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = GaplinPalette.Primary,
                unfocusedBorderColor = Color.Transparent,
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = GaplinPalette.PrimarySoft
            )
        )
    }
}

@Composable
private fun RadioStationRow(
    station: RadioStation,
    isFavorite: Boolean,
    isCurrent: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth()
            .clip(GaplinCorners.Control)
            .background(if (isCurrent) GaplinPalette.SurfaceRaised else GaplinPalette.Surface)
            .border(
                width = 1.dp,
                color = if (isCurrent) GaplinPalette.Primary.copy(alpha = .52f) else GaplinPalette.OutlineSoft,
                shape = GaplinCorners.Control
            )
            .clickable(onClick = onPlay)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(54.dp).clip(CircleShape)
                .background(Brush.linearGradient(GaplinGradients.Aurora))
                .border(1.dp, Color.White.copy(alpha = .25f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (isCurrent && playing) Icons.Default.Pause else Icons.Default.Radio,
                "Rádio",
                tint = Color.White,
                modifier = Modifier.size(26.dp)
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            if (isCurrent) {
                Text(
                    if (playing) "TOCANDO AGORA" else "PAUSADA",
                    color = GaplinPalette.PrimarySoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = .6.sp
                )
            }
            Text(
                station.name,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val details = listOf(
                station.locationLabel,
                station.genreLabel,
                station.bitrateLabel
            ).filter { it.isNotBlank() }.joinToString(" · ")
            Text(
                details.ifBlank { "Rádio Online" },
                color = GaplinPalette.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                if (isFavorite) "Remover dos favoritos" else "Favoritar",
                tint = if (isFavorite) GaplinPalette.Danger else GaplinPalette.TextSecondary,
                modifier = Modifier.size(22.dp)
            )
        }
        IconButton(onClick = onPlay) {
            Icon(
                if (isCurrent && playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (isCurrent && playing) "Pausar" else "Ouvir",
                tint = GaplinPalette.PrimarySoft,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
