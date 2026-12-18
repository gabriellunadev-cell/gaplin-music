package com.gaplin.music

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Diálogos de compartilhar/importar playlist (1.4.45, bloco 2).
 * Identidade Aurora: mesmos AlertDialog escuros do app, com violeta/ciano.
 */

private val TextMuted = GaplinPalette.TextSecondary

/** Diálogo "Compartilhar": mostra o link/código e oferece intent, copiar código ou copiar JSON. */
@Composable
fun SharePlaylistDialog(
    shared: SharedPlaylist,
    onShare: () -> Unit,
    onCopyCode: () -> Unit,
    onCopyJson: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.share_dialog_sub), color = TextMuted, fontSize = 13.sp)
                Text(
                    "${shared.name} • ${shared.items.size} faixas",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = shared.toShareLink(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(R.string.share_dialog_code_label)) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6
                )
                Text(
                    "O código começa com GAPLIN1: e carrega a playlist inteira. " +
                        "Sem VPS, o envio é direto entre aparelhos.",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onShare) { Text(stringResource(R.string.share_dialog_share)) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onCopyCode) { Text(stringResource(R.string.share_dialog_copy_code)) }
                TextButton(onClick = onCopyJson) { Text(stringResource(R.string.share_dialog_copy_json)) }
            }
        }
    )
}

/** Diálogo "Importar playlist": cola o código/link/JSON ou abre um arquivo JSON. */
@Composable
fun ImportPlaylistDialog(
    text: String,
    onTextChange: (String) -> Unit,
    error: String?,
    onPaste: () -> Unit,
    onPickFile: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_import_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    label = { Text(stringResource(R.string.share_import_hint)) },
                    placeholder = { Text("GAPLIN1:... ou gaplin://playlist?code=... ou {\"format\": ...}") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    maxLines = 8
                )
                if (error != null) {
                    Text(error, color = GaplinPalette.Danger, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPaste) { Text(stringResource(R.string.share_import_paste)) }
                    OutlinedButton(onClick = onPickFile) { Text(stringResource(R.string.share_import_file)) }
                }
                Text(
                    "Os itens com link entram na fila de Downloads. Os sem link " +
                        "aparecem na playlist como \"sem link para baixar\".",
                    color = TextMuted,
                    fontSize = 12.sp
                )
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = onImport) {
                Text(stringResource(R.string.share_import_button))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_cancel)) }
        }
    )
}

/** Resultado da importação: quantos entraram na fila e quais não puderam baixar. */
@Composable
fun ImportResultDialog(
    report: SharedPlaylistImportReport,
    onOpenDownloads: () -> Unit,
    onOpenPlaylist: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_import_result_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(report.playlistName, color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(R.string.share_import_result_queued, report.queued),
                    color = GaplinPalette.Positive
                )
                if (report.failed.isEmpty()) {
                    Text(
                        stringResource(R.string.share_import_result_none_failed),
                        color = TextMuted,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        stringResource(R.string.share_import_result_failed, report.failed.size),
                        color = GaplinPalette.Warning
                    )
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 180.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(report.failed) { item ->
                            Text("• $item", color = TextMuted, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onOpenDownloads) {
                Text(stringResource(R.string.share_import_open_downloads))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onOpenPlaylist) {
                    Text(stringResource(R.string.share_import_open_playlist))
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.dialog_close)) }
            }
        }
    )
}
