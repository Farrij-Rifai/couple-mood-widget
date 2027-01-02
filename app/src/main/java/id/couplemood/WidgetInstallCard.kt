package id.couplemood

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun WidgetInstallCard() {
    val context = LocalContext.current
    var chooseSize by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf("") }
    val manualInstructions =
        "Launcher HP ini belum mendukung pemasangan widget langsung. Tekan lama area kosong di layar utama, pilih Widget, lalu cari Couple Mood."

    fun request(wide: Boolean) {
        chooseSize = false
        message =
            try {
                val manager = AppWidgetManager.getInstance(context)
                val provider =
                    ComponentName(
                        context,
                        if (wide) WideReceiver::class.java else SquareReceiver::class.java,
                    )
                if (
                    manager.isRequestPinAppWidgetSupported &&
                        manager.requestPinAppWidget(provider, null, null)
                )
                    "Permintaan dikirim ke launcher. Konfirmasikan Tambahkan pada dialog HP untuk memasang widget."
                else manualInstructions
            } catch (_: RuntimeException) {
                manualInstructions
            }
    }

    Column {
        Text("Widget di layar utama")
        Text(
            "Pilih ukuran 2×2 atau 4×1, lalu konfirmasikan pemasangan di HP. Ketuk widget untuk membuka aplikasi."
        )
        Button(
            onClick = {
                chooseSize = true
                message = ""
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Tambahkan Widget")
        }
        if (message.isNotBlank()) Text(message)
    }
    if (chooseSize)
        AlertDialog(
            onDismissRequest = { chooseSize = false },
            title = { Text("Pilih ukuran widget") },
            text = {
                Column {
                    TextButton(onClick = { request(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Persegi · 2×2")
                    }
                    TextButton(onClick = { request(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text("Memanjang · 4×1")
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { chooseSize = false }) { Text("Batal") } },
        )
}
