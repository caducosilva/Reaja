package com.reaja.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Accent = Color(0xFFF87171)
private val TextPrimary = Color(0xFFF6F2EF)
private val TextMuted = Color(0xFFABA4AE)

@Composable
fun UpdateDialog(
    versionName: String,
    notes: String,
    downloading: Boolean,
    progress: Int,
    errorMessage: String?,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = {
            Text(
                text = "Nova versão $versionName",
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column {
                Text(
                    text = notes.ifBlank { "Há uma atualização disponível no GitHub." },
                    color = TextMuted,
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
                if (downloading) {
                    Spacer(modifier = Modifier.height(16.dp))
                    LinearProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = Accent
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Baixando... $progress%", color = TextMuted, fontSize = 13.sp)
                }
                errorMessage?.let {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(it, color = Color(0xFFFF6B62), fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdate,
                enabled = !downloading,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF0C0A0E)
                )
            ) {
                Text(if (errorMessage != null) "Tentar de novo" else "Atualizar", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !downloading) {
                Text("Depois", color = TextMuted)
            }
        },
        containerColor = Color(0xFF1D1A20)
    )
}
