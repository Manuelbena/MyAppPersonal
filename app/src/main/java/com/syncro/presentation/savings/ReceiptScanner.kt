package com.syncro.presentation.savings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.syncro.domain.model.ReceiptDraft
import com.syncro.domain.model.parseReceipt
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.time.LocalDate
import kotlin.coroutines.resume

/**
 * Leer un ticket: una foto (con la cámara o de la galería, sin pedir permisos) cuyo texto saca ML
 * Kit en el propio móvil (el modelo va dentro de la app: ni la foto ni el texto salen del móvil), y
 * con él [parseReceipt] prepara el gasto. [onDraft] recibe null si no se pudo leer nada.
 */
class ReceiptScanner internal constructor(
    val takePhoto: () -> Unit,
    val pickPhoto: () -> Unit,
    /** Leyendo el ticket (unos segundos la primera vez). */
    val isReading: Boolean
)

@Composable
fun rememberReceiptScanner(today: LocalDate, onDraft: (ReceiptDraft?) -> Unit): ReceiptScanner {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val currentOnDraft by rememberUpdatedState(onDraft)
    var reading by remember { mutableStateOf(false) }
    var pendingPhoto by remember { mutableStateOf<Uri?>(null) }

    fun read(uri: Uri) {
        reading = true
        scope.launch {
            val text = runCatching { context.recognizeText(uri) }.getOrNull()
            reading = false
            currentOnDraft(text?.takeIf { it.isNotBlank() }?.let { parseReceipt(it, today) })
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        pendingPhoto?.takeIf { saved }?.let(::read)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(::read)
    }
    return ReceiptScanner(
        takePhoto = {
            val uri = context.receiptPhotoUri()
            pendingPhoto = uri
            camera.launch(uri)
        },
        pickPhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        isReading = reading
    )
}

/** Dónde deja la cámara la foto: en la caché (se pisa la anterior; no hace falta guardarla). */
private fun Context.receiptPhotoUri(): Uri {
    val dir = File(cacheDir, "receipts").apply { mkdirs() }
    return FileProvider.getUriForFile(this, "$packageName.fileprovider", File(dir, "ticket.jpg"))
}

private suspend fun Context.recognizeText(uri: Uri): String {
    val image = InputImage.fromFilePath(this, uri)
    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    return try {
        suspendCancellableCoroutine { continuation ->
            recognizer.process(image)
                .addOnSuccessListener { continuation.resume(it.text) }
                .addOnFailureListener { continuation.resume("") }
        }
    } finally {
        recognizer.close()
    }
}
