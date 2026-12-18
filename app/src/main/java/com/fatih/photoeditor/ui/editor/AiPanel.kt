package com.fatih.photoeditor.ui.editor

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.fatih.photoeditor.ai.AiOperation
import com.fatih.photoeditor.ai.AiProvider
import com.fatih.photoeditor.ai.AiSettings
import com.fatih.photoeditor.ai.AiSettingsStore
import com.fatih.photoeditor.ui.theme.AppColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * What can be done with a finished AI picture. Each action reports through its callback whether it worked,
 * so the panel keeps the picture (it may have cost money to make) when it did not.
 */
class AiActions(
    /** Adds the picture as a layer on top of the photo; the photo itself stays as it is. */
    val addAsLayer: (Bitmap, (Boolean) -> Unit) -> Unit,
    /** Makes the picture the main photo of the edit. */
    val replaceMainPhoto: (Bitmap, (Boolean) -> Unit) -> Unit,
) {
    companion object {
        val None = AiActions(addAsLayer = { _, done -> done(false) }, replaceMainPhoto = { _, done -> done(false) })
    }
}

@Composable
fun AiPanel(source: Bitmap, landscape: Boolean, actions: AiActions) {
    val context = LocalContext.current
    val store = remember(context) { AiSettingsStore(context) }
    val provider = remember(context) { AiProvider(context) }
    val scope = rememberCoroutineScope()
    var settings by remember { mutableStateOf(store.read()) }
    var endpoint by remember { mutableStateOf(settings.endpoint) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var prompt by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showCostConfirm by remember { mutableStateOf(false) }
    var applying by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf(AiOperation.BACKGROUND_REMOVE) }

    Column(
        Modifier.fillMaxWidth().then(if (landscape) Modifier.verticalScroll(rememberScrollState()).padding(12.dp) else Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp)),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("AI PHOTO LAB", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Text("Hybrid AI • Offline + API provider", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { showSettings = true }) { Text("API SETTINGS") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiOperation.entries.forEach { operation ->
                FilterChip(selected = selected == operation, onClick = { selected = operation; message = null }, label = { Text(operation.title) })
            }
        }
        OutlinedTextField(
            value = prompt, onValueChange = { prompt = it }, modifier = Modifier.fillMaxWidth(), minLines = 1, maxLines = 2,
            label = { Text(if (selected == AiOperation.GENERATIVE_FILL || selected == AiOperation.BACKGROUND_REPLACE || selected == AiOperation.OBJECT_REMOVE) "Prompt / instruksi" else "Instruksi tambahan (opsional)") },
            placeholder = { Text("Contoh: ganti latar menjadi studio abu-abu") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !busy && (selected == AiOperation.OFFLINE_CUTOUT || (settings.endpoint.isNotBlank() && settings.apiKey.isNotBlank())), onClick = {
                if (selected == AiOperation.OFFLINE_CUTOUT) {
                    val input = source
                    busy = true; result = null; message = null; notice = null
                    scope.launch {
                        try { result = provider.process(input, selected, prompt, settings) }
                        catch (cancelled: CancellationException) { throw cancelled }
                        catch (error: Exception) { message = error.message ?: "Proses AI gagal." }
                        finally { busy = false }
                    }
                } else showCostConfirm = true
            }) { Text(if (busy) "Memproses…" else "Jalankan AI") }
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        result?.let { generated ->
            Text("HASIL AI", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !applying,
                    onClick = {
                        applying = true; message = null; notice = null
                        actions.replaceMainPhoto(generated) { ok ->
                            applying = false
                            if (ok) { result = null; notice = "Foto utama diganti dengan hasil AI." }
                            else message = "Foto utama tidak dapat diganti. Hasil AI masih tersimpan di sini, coba lagi."
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Ganti foto utama", maxLines = 2, textAlign = TextAlign.Center) }
                OutlinedButton(
                    enabled = !applying,
                    onClick = {
                        applying = true; message = null; notice = null
                        actions.addAsLayer(generated) { ok ->
                            applying = false
                            if (ok) { result = null; notice = "Hasil AI ditambahkan sebagai layer. Atur di tab Layer." }
                            else message = "Layer tidak dapat ditambahkan (batas layer tercapai atau memori penuh). Hasil AI masih tersimpan di sini."
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) { Text("Tambahkan sebagai layer", maxLines = 2, textAlign = TextAlign.Center) }
            }
            Image(generated.asImageBitmap(), contentDescription = "Hasil pemrosesan AI", modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).background(AppColors.Canvas, RoundedCornerShape(12.dp)))
            Text("Ganti foto utama: hasil AI menjadi foto dasar dan semua edit saat ini sudah termasuk di dalamnya (foto asli tidak diubah). Tambahkan sebagai layer: hasil AI ditumpuk di atas foto yang ada.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        notice?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
        message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (selected == AiOperation.OFFLINE_CUTOUT) Text("Offline: segmentasi subjek manusia menggunakan model ML Kit. Hasil terbaik untuk foto dengan satu orang yang terlihat jelas.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Text("Online: foto dikirim ke Cloudflare untuk diproses. Operasi online meminta konfirmasi biaya sebelum dijalankan.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }

    if (showCostConfirm) AlertDialog(
        onDismissRequest = { showCostConfirm = false },
        title = { Text("Konfirmasi penggunaan AI online") },
        text = {
            Text(if (selected == AiOperation.BACKGROUND_REMOVE)
                "Penghapusan latar online memakai Bria RMBG 3.0 dengan biaya sekitar US$0,018 per gambar. Fitur hanya berjalan jika admin sudah mengaktifkan batas harian di Worker. Offline Background Removal tetap gratis."
            else
                "Foto akan dikirim ke Cloudflare Workers AI. Pemakaian memakai alokasi gratis 10.000 Neurons per hari. Jika akun menggunakan Workers Paid dan alokasi terlampaui, pemakaian tambahan dapat ditagih. Lanjutkan hanya jika Anda menyetujui ketentuan ini.")
        },
        confirmButton = { TextButton(onClick = {
            showCostConfirm = false
            val input = source
            busy = true; result = null; message = null; notice = null
            scope.launch {
                try { result = provider.process(input, selected, prompt, settings) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { message = error.message ?: "Proses AI gagal." }
                finally { busy = false }
            }
        }) { Text("Setuju dan jalankan") } },
        dismissButton = { TextButton(onClick = { showCostConfirm = false }) { Text("Batal") } },
    )

    if (showSettings) AlertDialog(
        onDismissRequest = { showSettings = false },
        title = { Text("AI Provider Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(apiKey, { apiKey = it }, label = { Text("API Key / Bearer token") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Text("Endpoint default sudah diisi. Masukkan API_TOKEN yang sama dengan secret Worker. Token disimpan terenkripsi dengan Android Keystore. Jangan membagikan token.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = {
            val updated = AiSettings(endpoint.trim(), apiKey.trim())
            if (store.save(updated)) { settings = updated; showSettings = false; message = null }
            else { message = "Pengaturan terenkripsi tidak dapat disimpan pada perangkat ini."; showSettings = false }
        }) { Text("Simpan") } },
        dismissButton = { TextButton(onClick = { showSettings = false }) { Text("Batal") } },
    )
}
