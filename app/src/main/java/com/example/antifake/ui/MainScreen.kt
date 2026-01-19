package com.example.antifake.ui

import android.app.Activity
import android.net.Uri
import android.view.ViewGroup
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.antifake.analyzer.VideoAnalyzer
import com.example.antifake.model.C2PAResult
import com.example.antifake.model.WeakIndicator
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? Activity

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var playbackError by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }

    var checkResult by remember { mutableStateOf<String?>(null) }
    var weakIndicators by remember { mutableStateOf<List<WeakIndicator>>(emptyList()) }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            playbackError = false
            checking = true
            checkResult = null
            weakIndicators = emptyList()

            scope.launch {
                val report = VideoAnalyzer.analyzeFull(context, it)

                checkResult = buildCheckResult(report.c2pa)
                weakIndicators = report.weakIndicators

                checking = false
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // Верхние кнопки закреплены
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Button(
                onClick = { videoPickerLauncher.launch("video/*") },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Выбрать видео")
            }

            Button(
                onClick = { activity?.finish() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Выход из приложения")
            }
        }

        // Прокручиваемая область для видео и текста
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

            selectedVideoUri?.let { uri ->
                key(uri) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                setVideoURI(uri)
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    playbackError = true
                                    true
                                }
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    500
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(500.dp)
                    )
                }
            }

            if (playbackError) {
                Text(
                    text = "Ошибка воспроизведения видео",
                    color = MaterialTheme.colorScheme.error
                )
            }

            if (checking) {
                Text("Идет анализ...")
            }

            checkResult?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyLarge
                )
            }

            if (weakIndicators.isNotEmpty()) {
                Text(
                    text = "Обнаружены слабые индикаторы:",
                    style = MaterialTheme.typography.titleMedium
                )

                weakIndicators.forEach {
                    Text(
                        text = "• ${it.description}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}


/**
 * Формирование текста результата C2PA
 */
private fun buildCheckResult(c2pa: C2PAResult): String {
    return when (c2pa) {
        is C2PAResult.Found ->
            "Видео содержит маркеры C2PA (${c2pa.sources.joinToString()})"

        C2PAResult.NotFound ->
            "Маркеры C2PA не обнаружены"

        is C2PAResult.Error ->
            "Ошибка анализа: ${c2pa.message}"
    }
}
