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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade

/** Aba da tela de TV: canais ao vivo ou VOD (filmes/séries). */
enum class TvMode { LIVE, VOD }

/**
 * Canais de TV com Xtream Codes (1.4.45, bloco 4): formulário de conexão
 * (servidor, usuário e senha do painel do usuário), lista de categorias e
 * canais ao vivo + VOD por categoria, tocando no player de vídeo existente.
 *
 * Tela autocontida (não reusa os `private fun`s da MainActivity): cabeçalho,
 * busca e cartões seguem o mesmo visual Aurora da tela de Rádio. As
 * credenciais ficam SÓ no aparelho (DataStore) — a tela nunca as exibe
 * depois de conectada, só o endereço do servidor.
 *
 * 1.4.48: cada linha de canal mostra o programa atual e o próximo (EPG
 * decodificado de base64, com horário local); sem grade, "Sem programação
 * no momento". Os chips de categoria rolam até o fim sem cortar o último.
 */
@Composable
fun TvScreen(
    connected: Boolean,
    serverInput: String,
    onServerInputChange: (String) -> Unit,
    usernameInput: String,
    onUsernameInputChange: (String) -> Unit,
    passwordInput: String,
    onPasswordInputChange: (String) -> Unit,
    savedHostLabel: String,
    isConnecting: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    accountStatus: String?,
    mode: TvMode,
    onModeChange: (TvMode) -> Unit,
    liveCategories: List<XtreamCategory>,
    selectedLiveCategoryId: String?,
    liveStreams: List<XtreamLiveStream>,
    vodCategories: List<XtreamCategory>,
    selectedVodCategoryId: String?,
    vodStreams: List<XtreamVodStream>,
    query: String,
    onQueryChange: (String) -> Unit,
    currentLiveStreamId: Int?,
    currentVodStreamId: Int?,
    playing: Boolean,
    nowPlayingEpg: String?,
    liveEpg: Map<Int, List<XtreamEpgEntry>> = emptyMap(),
    onRequestLiveEpg: (Int) -> Unit = {},
    onConnect: () -> Unit,
    onDisconnect: () -> Unit,
    onSelectLiveCategory: (String?) -> Unit,
    onSelectVodCategory: (String?) -> Unit,
    onPlayLive: (XtreamLiveStream) -> Unit,
    onPlayVod: (XtreamVodStream) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
            }
            Text(
                "Canais de TV",
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            GaplinStatusPill(
                text = if (connected) "Conectado" else "Desconectado",
                tint = if (connected) GaplinPalette.Positive else GaplinPalette.TextSecondary
            )
        }
        Spacer(Modifier.height(8.dp))

        if (!connected) {
            TvConnectForm(
                serverInput = serverInput,
                onServerInputChange = onServerInputChange,
                usernameInput = usernameInput,
                onUsernameInputChange = onUsernameInputChange,
                passwordInput = passwordInput,
                onPasswordInputChange = onPasswordInputChange,
                isConnecting = isConnecting,
                errorMessage = errorMessage,
                onConnect = onConnect
            )
            return
        }

        if (errorMessage != null) {
            TvErrorBanner(errorMessage, onRetry)
        }
        // Conta conectada: endereço + estado da assinatura + sair.
        Row(
            Modifier.fillMaxWidth()
                .padding(bottom = 8.dp)
                .clip(GaplinCorners.Control)
                .background(GaplinPalette.Surface)
                .border(1.dp, GaplinPalette.OutlineSoft, GaplinCorners.Control)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    savedHostLabel.ifBlank { "Painel Xtream Codes" },
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    accountStatus ?: "Conta ativa",
                    color = GaplinPalette.TextSecondary,
                    fontSize = 11.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onDisconnect) {
                Text("Sair e esquecer", fontSize = 12.sp)
            }
        }
        if (nowPlayingEpg != null) {
            Row(
                Modifier.fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(GaplinCorners.Control)
                    .background(GaplinPalette.Primary.copy(alpha = .12f))
                    .border(1.dp, GaplinPalette.Primary.copy(alpha = .30f), GaplinCorners.Control)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Default.LiveTv, "Assistindo",
                    tint = GaplinPalette.PrimarySoft, modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Agora: $nowPlayingEpg",
                    color = GaplinPalette.PrimarySoft,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        // Ao vivo / Filmes e séries.
        Row(
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvModeChip(
                label = "Ao vivo",
                selected = mode == TvMode.LIVE,
                onClick = { onModeChange(TvMode.LIVE) },
                modifier = Modifier.weight(1f)
            )
            TvModeChip(
                label = "Filmes e séries",
                selected = mode == TvMode.VOD,
                onClick = { onModeChange(TvMode.VOD) },
                modifier = Modifier.weight(1f)
            )
        }
        TvSearchBox(query, onQueryChange)
        val categories = if (mode == TvMode.LIVE) liveCategories else vodCategories
        val selectedCategoryId =
            if (mode == TvMode.LIVE) selectedLiveCategoryId else selectedVodCategoryId
        val onSelectCategory =
            if (mode == TvMode.LIVE) onSelectLiveCategory else onSelectVodCategory
        if (categories.isNotEmpty()) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                // Padding final para o último chip não ficar cortado na borda
                // direita (1.4.48): sem ele, a rolagem para no meio do chip.
                contentPadding = PaddingValues(end = 16.dp, bottom = 8.dp)
            ) {
                item {
                    TvCategoryChip(
                        label = "Todas",
                        selected = selectedCategoryId == null,
                        onClick = { onSelectCategory(null) }
                    )
                }
                items(categories, key = { it.categoryId }) { category ->
                    TvCategoryChip(
                        label = category.name,
                        selected = selectedCategoryId == category.categoryId,
                        onClick = { onSelectCategory(category.categoryId) }
                    )
                }
            }
        }
        val categoryNameById = categories.associate { it.categoryId to it.name }
        val filteredLive = liveStreams.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true)
        }
        val filteredVod = vodStreams.filter {
            query.isBlank() || it.name.contains(query, ignoreCase = true)
        }
        if (isLoading && liveStreams.isEmpty() && vodStreams.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = GaplinPalette.PrimarySoft)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Carregando canais…",
                        color = GaplinPalette.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }
            return
        }
        val showingLive = mode == TvMode.LIVE
        val visibleCount = if (showingLive) filteredLive.size else filteredVod.size
        if (visibleCount == 0 && !isLoading) {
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
                    Icon(
                        if (showingLive) Icons.Default.LiveTv else Icons.Default.Movie,
                        if (showingLive) "TV" else "Filmes",
                        tint = GaplinPalette.PrimarySoft,
                        modifier = Modifier.size(30.dp)
                    )
                }
                Spacer(Modifier.height(13.dp))
                Text(
                    if (query.isNotBlank()) "Nada por aqui" else "Nenhum canal nesta lista",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    if (query.isNotBlank()) "Nenhum item corresponde a \"$query\". Tente outro nome."
                    else if (showingLive) "Este painel não devolveu canais ao vivo. Toque em \"Tentar de novo\"."
                    else "Este painel não devolveu filmes ou séries. Toque em \"Tentar de novo\".",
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
            if (showingLive) {
                item {
                    Text(
                        "CANAIS AO VIVO",
                        color = GaplinPalette.PrimarySoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(filteredLive, key = { it.streamId }) { stream ->
                    // EPG do canal (1.4.48): busca só dos canais visíveis,
                    // com cache na MainActivity; grade vazia mostra
                    // "Sem programação no momento" em vez de lixo.
                    LaunchedEffect(stream.streamId) { onRequestLiveEpg(stream.streamId) }
                    val epgEntries = liveEpg[stream.streamId]
                    val (currentEpg, nextEpg) = if (epgEntries == null) null to null
                    else XtreamCodesRepository.pickCurrentAndNextEpg(epgEntries)
                    val epgLine = when {
                        epgEntries == null -> null // ainda carregando: não inventa nada
                        currentEpg != null -> formatEpgLine("Agora", currentEpg)
                        nextEpg != null -> formatEpgLine("A seguir", nextEpg)
                        else -> "Sem programação no momento"
                    }
                    val epgNextLine = if (currentEpg != null && nextEpg != null)
                        formatEpgLine("A seguir", nextEpg) else null
                    TvStreamRow(
                        title = stream.name,
                        subtitle = categoryNameById[stream.categoryId] ?: "Ao vivo",
                        epgLine = epgLine,
                        epgNextLine = epgNextLine,
                        logoUrl = stream.icon,
                        isCurrent = stream.streamId == currentLiveStreamId,
                        playing = playing,
                        onPlay = { onPlayLive(stream) }
                    )
                }
            } else {
                item {
                    Text(
                        "FILMES E SÉRIES",
                        color = GaplinPalette.PrimarySoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(filteredVod, key = { it.streamId }) { stream ->
                    TvStreamRow(
                        title = stream.name,
                        subtitle = listOf(stream.ratingLabel, stream.plot)
                            .filter { it.isNotBlank() }
                            .joinToString(" · ")
                            .ifBlank { "Filme ou série" },
                        logoUrl = stream.cover.ifBlank { stream.icon },
                        isCurrent = stream.streamId == currentVodStreamId,
                        playing = playing,
                        onPlay = { onPlayVod(stream) }
                    )
                }
            }
            if (isLoading) {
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
private fun TvConnectForm(
    serverInput: String,
    onServerInputChange: (String) -> Unit,
    usernameInput: String,
    onUsernameInputChange: (String) -> Unit,
    passwordInput: String,
    onPasswordInputChange: (String) -> Unit,
    isConnecting: Boolean,
    errorMessage: String?,
    onConnect: () -> Unit
) {
    var passwordVisible by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(top = 4.dp)) {
        Box(
            Modifier.size(64.dp).clip(RoundedCornerShape(21.dp))
                .background(GaplinPalette.Primary.copy(alpha = .13f))
                .border(1.dp, GaplinPalette.Primary.copy(alpha = .22f), RoundedCornerShape(21.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Default.LiveTv, "TV",
                tint = GaplinPalette.PrimarySoft, modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.height(13.dp))
        Text(
            "Assista aos canais do seu painel",
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
        Spacer(Modifier.height(5.dp))
        Text(
            "Informe os dados do seu painel Xtream Codes — os mesmos que o seu " +
                "provedor de IPTV passou (endereço do servidor, usuário e senha). " +
                "Os dados ficam guardados só neste aparelho e nunca saem daqui.",
            color = GaplinPalette.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(16.dp))
        TvTextField(
            value = serverInput,
            onValueChange = onServerInputChange,
            label = "Endereço do servidor",
            placeholder = "http://provedor.com:8080",
            keyboardType = KeyboardType.Uri
        )
        Spacer(Modifier.height(10.dp))
        TvTextField(
            value = usernameInput,
            onValueChange = onUsernameInputChange,
            label = "Usuário",
            placeholder = "Seu usuário do painel"
        )
        Spacer(Modifier.height(10.dp))
        TvTextField(
            value = passwordInput,
            onValueChange = onPasswordInputChange,
            label = "Senha",
            placeholder = "Sua senha do painel",
            keyboardType = KeyboardType.Password,
            visualTransformation = if (passwordVisible) VisualTransformation.None
            else PasswordVisualTransformation(),
            trailing = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(
                        if (passwordVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        if (passwordVisible) "Ocultar senha" else "Mostrar senha",
                        tint = GaplinPalette.TextSecondary
                    )
                }
            }
        )
        if (errorMessage != null) {
            Spacer(Modifier.height(12.dp))
            TvErrorBanner(errorMessage, onRetry = null)
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onConnect,
            enabled = !isConnecting,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = GaplinCorners.Control,
            colors = ButtonDefaults.buttonColors(
                containerColor = GaplinPalette.Primary,
                contentColor = Color.White,
                disabledContainerColor = GaplinPalette.Primary.copy(alpha = .45f)
            )
        ) {
            if (isConnecting) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                if (isConnecting) "Conectando…" else "Conectar",
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Onde consigo esses dados? Eles vêm do seu provedor de IPTV, no " +
                "e-mail ou aplicativo onde você contratou o serviço. O Gaplin não " +
                "vende nem fornece canais — ele só reproduz o conteúdo do painel " +
                "que você já assina. Sem esses dados, a tela não tem o que mostrar.",
            color = GaplinPalette.TextSecondary,
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun TvErrorBanner(message: String, onRetry: (() -> Unit)?) {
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
            message,
            color = GaplinPalette.Warning,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
        if (onRetry != null) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, "Tentar novamente", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Tentar de novo", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun TvTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailing: @Composable (() -> Unit)? = null
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            label,
            color = GaplinPalette.PrimarySoft,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 5.dp)
        )
        val shape = RoundedCornerShape(15.dp)
        Box(
            Modifier.fillMaxWidth()
                .clip(shape)
                .background(GaplinPalette.Surface)
                .border(1.dp, GaplinPalette.Outline, shape)
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                placeholder = { Text(placeholder, color = GaplinPalette.TextSecondary) },
                singleLine = true,
                shape = shape,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                visualTransformation = visualTransformation,
                trailingIcon = trailing,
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
}

@Composable
private fun TvSearchBox(value: String, onChange: (String) -> Unit) {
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
            placeholder = { Text("Buscar canal, filme ou série…", color = GaplinPalette.TextSecondary) },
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
private fun TvModeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(GaplinCorners.Control)
            .then(
                if (selected) Modifier.background(Brush.linearGradient(GaplinGradients.Aurora))
                else Modifier.background(GaplinPalette.Surface)
            )
            .border(
                1.dp,
                if (selected) Color.Transparent else GaplinPalette.Outline,
                GaplinCorners.Control
            )
            .clickable(onClick = onClick)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) Color.White else GaplinPalette.TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
        )
    }
}

@Composable
private fun TvCategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        Modifier
            .clip(CircleShape)
            .background(
                if (selected) GaplinPalette.Primary.copy(alpha = .28f)
                else GaplinPalette.Surface
            )
            .border(
                1.dp,
                if (selected) GaplinPalette.Primary else GaplinPalette.OutlineSoft,
                CircleShape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            color = if (selected) GaplinPalette.PrimarySoft else GaplinPalette.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

/** "Agora: Casos Arquivados • 10:00–11:00" (horário local, quando houver). */
private fun formatEpgLine(prefix: String, entry: XtreamEpgEntry): String {
    val time = entry.timeRangeLabel.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
    return "$prefix: ${entry.title}$time"
}

@Composable
private fun TvStreamRow(
    title: String,
    subtitle: String,
    logoUrl: String,
    isCurrent: Boolean,
    playing: Boolean,
    onPlay: () -> Unit,
    epgLine: String? = null,
    epgNextLine: String? = null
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
            Modifier.size(54.dp).clip(RoundedCornerShape(12.dp))
                .background(Brush.linearGradient(GaplinGradients.Aurora))
                .border(1.dp, Color.White.copy(alpha = .25f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (logoUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(logoUrl)
                        .crossfade(true)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .build(),
                    placeholder = painterResource(R.drawable.ic_gaplin_logo),
                    error = painterResource(R.drawable.ic_gaplin_logo),
                    contentDescription = "Logo de $title",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    Icons.Default.LiveTv, "Canal",
                    tint = Color.White, modifier = Modifier.size(26.dp)
                )
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 11.dp)) {
            if (isCurrent) {
                Text(
                    if (playing) "ASSISTINDO AGORA" else "PAUSADO",
                    color = GaplinPalette.PrimarySoft,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = .6.sp
                )
            }
            Text(
                title,
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                subtitle.ifBlank { "Canal de TV" },
                color = GaplinPalette.TextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            // Programa atual/próximo do EPG (1.4.48): só aparece quando a
            // grade já foi carregada; sem grade, "Sem programação no momento".
            if (epgLine != null) {
                Text(
                    epgLine,
                    color = if (epgLine.startsWith("Agora:")) GaplinPalette.PrimarySoft
                    else GaplinPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (epgNextLine != null) {
                Text(
                    epgNextLine,
                    color = GaplinPalette.TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(onClick = onPlay) {
            Icon(
                if (isCurrent && playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (isCurrent && playing) "Pausar" else "Assistir",
                tint = GaplinPalette.PrimarySoft,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}
