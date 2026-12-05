package com.syncro.presentation.components

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

/**
 * Hablarle a la app: sale la taza (la mascota del onboarding) preguntando "¿En qué te ayudo?" y
 * escucha con el reconocimiento de voz del móvil, enseñando lo que va entendiendo. Devuelve la
 * acción que lo abre; [onText] recibe lo dicho al terminar (nada si se cancela).
 *
 * Necesita el permiso de micrófono (se pide la primera vez). Sin él, o si el móvil no deja usar
 * el reconocimiento dentro de las apps, se abre el dictado del sistema, como antes. El audio lo
 * trata el servicio de voz del móvil (en español y sin red si tiene el idioma descargado): la app
 * solo recibe el texto.
 *
 * [hint] es lo que se le sugiere decir debajo de la pregunta ("Dime la tarea y el día").
 */
@Composable
fun rememberVoiceInput(hint: String, onText: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentOnText by rememberUpdatedState(onText)
    var listening by remember { mutableStateOf(false) }

    // El dictado del sistema: sin permiso de micrófono o sin reconocimiento disponible para apps
    val systemLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            ?.takeIf { it.isNotBlank() }
            ?.let(currentOnText)
    }
    val startSystem: () -> Unit = {
        try {
            systemLauncher.launch(recognizerIntent().putExtra(RecognizerIntent.EXTRA_PROMPT, "¿En qué te ayudo?"))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "Este móvil no tiene dictado por voz", Toast.LENGTH_SHORT).show()
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) listening = true else startSystem()
    }

    if (listening) {
        VoiceListeningSheet(
            hint = hint,
            onResult = { text ->
                listening = false
                currentOnText(text)
            },
            onDismiss = { listening = false }
        )
    }

    return {
        when {
            !SpeechRecognizer.isRecognitionAvailable(context) -> startSystem()
            context.hasMicPermission() -> listening = true
            else -> permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
}

private fun Context.hasMicPermission() =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

private fun recognizerIntent() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES")
    .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)

/**
 * La taza escuchando: se agranda un poco con la voz, debajo "¿En qué te ayudo?" y lo que va
 * entendiendo. Si no oye nada, lo dice y deja probar otra vez.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceListeningSheet(hint: String, onResult: (String) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val currentOnResult by rememberUpdatedState(onResult)
    var heard by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var level by remember { mutableFloatStateOf(0f) }
    // Cada intento es un reconocedor nuevo (tras un error se vuelve a empezar de cero)
    var attempt by remember { mutableIntStateOf(0) }

    DisposableEffect(attempt) {
        heard = ""
        problem = null
        val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            // De -2 a 10 dB más o menos: lo justo para que la taza "respire" con la voz
            override fun onRmsChanged(rmsdB: Float) { level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() { level = 0f }
            override fun onError(error: Int) {
                level = 0f
                problem = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No te he oído bien 🙉"
                    SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                        "Sin conexión no puedo escucharte. Descarga el español sin conexión en los ajustes de voz del móvil."
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Necesito permiso para usar el micrófono"
                    else -> "Algo ha fallado al escucharte"
                }
            }
            override fun onResults(results: Bundle?) {
                val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()
                if (text.isNullOrEmpty()) problem = "No te he oído bien 🙉" else currentOnResult(text)
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?.let { heard = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        recognizer.startListening(recognizerIntent().putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true))
        onDispose {
            recognizer.cancel()
            recognizer.destroy()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            val scale by animateFloatAsState(if (problem == null) 1f + level * 0.12f else 1f, label = "voiceLevel")
            Box(contentAlignment = Alignment.Center) {
                // Un halo que crece con la voz, detrás de la taza
                Box(
                    Modifier
                        .size(168.dp)
                        .scale(0.85f + level * 0.25f)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = if (problem == null) 0.12f + level * 0.18f else 0.06f))
                )
                MascotVideo(modifier = Modifier.size(140.dp).scale(scale).clip(CircleShape))
            }
            Text(
                problem ?: "¿En qué te ayudo?",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                heard.ifEmpty { if (problem == null) "Te escucho… $hint" else "" },
                style = MaterialTheme.typography.bodyLarge,
                fontStyle = if (heard.isEmpty()) FontStyle.Normal else FontStyle.Italic,
                color = if (heard.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.heightIn(min = 48.dp)
            )
            if (problem != null) {
                Button(onClick = { attempt++ }) { Text("Probar otra vez") }
            }
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    }
}
