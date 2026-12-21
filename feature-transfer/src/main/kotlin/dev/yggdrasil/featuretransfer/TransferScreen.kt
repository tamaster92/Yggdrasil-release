package dev.yggdrasil.featuretransfer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import dev.yggdrasil.core.design.Hint
import dev.yggdrasil.core.design.YggList
import dev.yggdrasil.core.design.YggPage
import dev.yggdrasil.core.design.YggRow
import dev.yggdrasil.core.design.YggTheme
import dev.yggdrasil.core.model.TransferFile
import dev.yggdrasil.core.model.TransferState

private const val QR_QUIET_ZONE = 1
private const val PERCENT = 100

/** "Sending 42%", "Done" or why it failed. */
fun TransferFile.label(): String =
    when (status) {
        "done" -> "Done"
        "failed" -> note.ifEmpty { "Failed" }
        else -> if (total > 0) "${received * PERCENT / total}%" else "Starting"
    }

/** Bottom screen of Transfer: the address and PIN to type on another device, a QR code for the address, and what has arrived. */
@Composable
fun TransferScreen(state: TransferState, modifier: Modifier = Modifier) {
    YggPage("Transfer", listOf(Hint("B", "Stop and go back")), modifier) {
        if (!state.running) {
            Text(state.message.ifEmpty { "Starting…" }, style = YggTheme.type.body, color = YggTheme.colors.textMuted)
            return@YggPage
        }
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Qr(state.url, Modifier.size(200.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("On a PC or phone on the same Wi-Fi, open", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
                Text(state.url, style = YggTheme.type.heading, color = YggTheme.colors.accent)
                Text("and enter the PIN", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
                Text(state.pin, style = YggTheme.type.title, color = YggTheme.colors.text)
            }
        }
        if (state.message.isNotEmpty()) Text(state.message, style = YggTheme.type.body, color = YggTheme.colors.textSoft)
        if (state.files.isEmpty()) {
            Text("Nothing sent yet.", style = YggTheme.type.body, color = YggTheme.colors.textMuted)
        } else {
            YggList(Modifier.weight(1f)) {
                items(state.files, key = { it.id }) { f -> YggRow("${f.name} · ${f.systemName}", trailing = f.label()) }
            }
        }
    }
}

/** A QR code for [text], drawn as squares so it needs no bitmap. */
@Composable
fun Qr(text: String, modifier: Modifier = Modifier) {
    val matrix =
        remember(text) {
            runCatching {
                QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to QR_QUIET_ZONE))
            }.getOrNull()
        }
    Canvas(modifier.background(Color.White)) {
        val m = matrix ?: return@Canvas
        val cell = size.minDimension / m.width
        for (x in 0 until m.width) {
            for (y in 0 until m.height) {
                if (m.get(x, y)) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
            }
        }
    }
}
