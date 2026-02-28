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
import com.example.antifake.network.ApiClient
import com.example.antifake.network.UploadRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

@Composable
fun MainScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val activity = context as? Activity

    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var playbackError by remember { mutableStateOf(false) }

    // ===== ЛОКАЛЬНЫЙ АНАЛИЗ (НЕ ТРОГАЕМ СМЫСЛ) =====
    var checking by remember { mutableStateOf(false) }
    var checkResult by remember { mutableStateOf<String?>(null) }
    var weakIndicators by remember { mutableStateOf<List<WeakIndicator>>(emptyList()) }

    // ===== СЕРВЕР (ДОБАВЛЕНО) =====
    var serverChecking by remember { mutableStateOf(false) }
    var serverText by remember { mutableStateOf<String?>(null) }
    var serverFramesText by remember { mutableStateOf<String?>(null) }
    var serverJobId by remember { mutableStateOf<String?>(null) }
    var serverJob: Job? by remember { mutableStateOf(null) }

    val uploadRepo = remember { UploadRepository(ApiClient.api) }
    val scrollState = rememberScrollState()

    fun startServerAttempt(uri: Uri) {
        serverChecking = true
        serverText = null
        serverFramesText = null
        serverJobId = null

        serverJob?.cancel()
        serverJob = scope.launch {
            try {
                val resp = uploadRepo.uploadForAnalysis(context, uri, framesCount = 5)
                serverJobId = resp.job_id

                if (resp.status == "ok") {
                    val ms = resp.elapsed_ms
                    serverText = buildString {
                        append("Сервер: ok")
                        if (!resp.job_id.isNullOrBlank()) append(", job_id=${resp.job_id}")
                        if (ms != null) append(", ${ms}ms")
                    }

                    val framesCount = resp.frames?.frames?.size ?: 0
                    val duration = resp.frames?.duration_sec
                    val firstUrl = resp.frames?.frames?.firstOrNull()?.url
                    serverFramesText = buildString {
                        append("Кадры: $framesCount")
                        if (duration != null) append(", длительность ~ ${duration}s")
                        if (!firstUrl.isNullOrBlank()) {
                            val full = ApiClient.baseUrl() + firstUrl
                            append("\nПример кадра: $full")
                        }
                    }
                } else {
                    val err = resp.error ?: "unknown error"
                    serverText = "Сервер: error${if (!resp.job_id.isNullOrBlank()) ", job_id=${resp.job_id}" else ""}"
                    serverFramesText = "Причина: $err"
                }
            } catch (e: CancellationException) {
                serverText = "Сервер: остановлено пользователем"
                serverFramesText = null
            } catch (e: Exception) {
                val msg = e.message ?: e::class.java.simpleName
                serverText = "Сервер: ошибка запроса"
                serverFramesText = msg
            } finally {
                serverChecking = false
            }
        }
    }

    fun stopServerAttempt() {
        serverJob?.cancel()
        serverJob = null
        serverChecking = false
        if (serverText == null) serverText = "Сервер: остановлено пользователем"
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            selectedVideoUri = it
            playbackError = false

            // ===== ЛОКАЛЬНЫЙ АНАЛИЗ (как было по смыслу) =====
            checking = true
            checkResult = null
            weakIndicators = emptyList()

            // ===== СЕРВЕР: автоматическая попытка =====
            startServerAttempt(it)

            scope.launch {
                val report = VideoAnalyzer.analyzeFull(context, it)
                checkResult = buildCheckResult(report.c2pa)
                weakIndicators = report.weakIndicators
                checking = false
            }
        }
    }

    // Нижняя “плавающая” панель для сервера — всегда доступна во время обработки
    Scaffold(
        bottomBar = {
            if (serverChecking) {
                Surface(
                    tonalElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp))
                            Text(
                                text = "Загрузка/обработка на сервере…",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Button(
                            onClick = { stopServerAttempt() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Остановить серверную обработку")
                        }
                    }
                }
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            // верхние кнопки (как у тебя)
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

            // контент (прокрутка)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                val uri = selectedVideoUri
                if (uri != null) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(500.dp),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                                setOnErrorListener { _, _, _ ->
                                    playbackError = true
                                    true
                                }
                            }
                        },
                        update = { videoView ->
                            playbackError = false
                            videoView.stopPlayback()
                            videoView.setVideoURI(uri)
                            videoView.start()
                        }
                    )
                }

                if (playbackError) {
                    Text(
                        text = "Ошибка воспроизведения видео",
                        color = MaterialTheme.colorScheme.error
                    )
                }

                // ===== ЛОКАЛЬНЫЙ АНАЛИЗ (как было) =====
                if (checking) {
                    Text("Идет анализ...")
                }

                checkResult?.let {
                    Text(text = it, style = MaterialTheme.typography.bodyLarge)
                }

                if (weakIndicators.isNotEmpty()) {
                    Text(
                        text = "Обнаружены слабые индикаторы:",
                        style = MaterialTheme.typography.titleMedium
                    )
                    weakIndicators.forEach {
                        Text(text = "• ${it.description}", style = MaterialTheme.typography.bodyMedium)
                    }
                }

                // ===== СЕРВЕР: блок показываем только если есть что показать (или идёт обработка) =====
                val shouldShowServerBlock =
                    serverChecking || serverText != null || serverFramesText != null

                if (shouldShowServerBlock) {
                    HorizontalDivider()
                    Text("Серверная обработка:", style = MaterialTheme.typography.titleMedium)

                    // Во время обработки подробный текст может быть пустым — ок
                    serverText?.let { Text(it) }
                    serverFramesText?.let { Text(it) }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

private fun buildCheckResult(c2pa: C2PAResult): String {
    return when (c2pa) {
        is C2PAResult.Found -> "Видео содержит маркеры C2PA (${c2pa.sources.joinToString()})"
        C2PAResult.NotFound -> "Маркеры C2PA не обнаружены"
        is C2PAResult.Error -> "Ошибка анализа: ${c2pa.message}"
    }
}