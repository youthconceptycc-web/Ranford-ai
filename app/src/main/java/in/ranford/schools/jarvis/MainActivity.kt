package `in`.ranford.schools.jarvis

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.launch
import java.util.Locale

class MainActivity : ComponentActivity() {
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tts = TextToSpeech(this) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale("hi", "IN")
                tts?.setPitch(0.82f)
                tts?.setSpeechRate(0.92f)
                ttsReady = true
            }
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                JarvisScreen(
                    onSpeak = { text ->
                        if (ttsReady && text.isNotBlank()) {
                            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis_utt")
                        }
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun JarvisScreen(onSpeak: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("ranford_jarvis_prefs", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    val geminiClient = remember { GeminiClient() }
    val companionClient = remember { CompanionClient() }

    var apiKey by remember { mutableStateOf(prefs.getString("gemini_api_key", "") ?: "") }
    var companionUrl by remember { mutableStateOf(prefs.getString("companion_url", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }

    var promptText by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf("AI TEACHER ONLINE") }
    var responseText by remember { mutableStateOf("Yes, I am Ranfordian AI Teacher and Assistant. Main aapki kis prakar madad kar sakta hoon?") }
    var isLoading by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(700)
        onSpeak("Yes, I am Ranfordian AI Teacher and Assistant. Main aapki kis prakar madad kar sakta hoon?")
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun setFaceState(state: String) {
        webViewRef?.post {
            webViewRef?.evaluateJavascript("if (window.setFaceState) { window.setFaceState('$state'); }", null)
        }
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val matches = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            val spoken = matches?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                promptText = spoken
                val lower = spoken.lowercase(Locale.ROOT)
                if (lower.startsWith("youtube ") || lower.startsWith("यूट्यूब ")) {
                    val term = spoken.substringAfter(" ").trim()
                    val url = "https://www.youtube.com/results?search_query=" + Uri.encode(term)
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    responseText = "YouTube par aapki search khol raha hoon: $term"
                    statusText = "YOUTUBE"
                    setFaceState("speaking")
                    onSpeak(responseText)
                    return@rememberLauncherForActivityResult
                }
                if (lower.startsWith("search ") || lower.startsWith("google ") || lower.startsWith("web ") || lower.startsWith("internet par ")) {
                    val term = spoken.substringAfter(" ").trim()
                    val url = "https://www.google.com/search?q=" + Uri.encode(term)
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                    responseText = "Internet par aapki search khol raha hoon: $term"
                    statusText = "WEB SEARCH"
                    setFaceState("speaking")
                    onSpeak(responseText)
                    return@rememberLauncherForActivityResult
                }
                isLoading = true
                statusText = "THINKING..."
                setFaceState("thinking")
                scope.launch {
                    val res = geminiClient.askGemini(
                        apiKey = apiKey,
                        systemInstruction = "You are Ranfordian AI Teacher and Assistant, the official AI assistant for Ranford Group of Schools. For any question about Ranford Group, its schools, branches, admissions, curriculum, timings, contact details, management, facilities or policies, prioritize and search the official website https://ranfordgroup.in/ and especially https://ranfordgroup.in/education/. Treat official website information as the primary source, clearly say when a detail is not published there, and never invent school policies, fees, branch details or contact numbers. For general knowledge and current topics, use Google Search grounding. Answer in the user's language (Hindi/Hinglish/English), in a warm professional teacher voice.",
                        userPrompt = spoken
                    )
                    isLoading = false
                    res.onSuccess { reply ->
                        responseText = reply
                        statusText = "SPEAKING"
                        setFaceState("speaking")
                        onSpeak(reply)
                    }.onFailure { err ->
                        responseText = err.message ?: "Error occurred"
                        statusText = "ERROR"
                        setFaceState("idle")
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060B19))
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color(0xFF123A68),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD4AF37)),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("R", color = Color(0xFFFFD66B), fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.headlineSmall)
                    }
                }
                Column {
                    Text("RANFORDIAN AI", color = Color(0xFFD4AF37), fontWeight = FontWeight.Bold)
                    Text("AI ROBOT TEACHER & ASSISTANT", color = Color(0xFF8CCFFF), style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = statusText,
                    color = Color(0xFF38BDF8),
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Button(onClick = { showSettings = !showSettings }) {
                    Text(if (showSettings) "Close" else "Settings")
                }
            }
        }

        if (showSettings) {
            Spacer(modifier = Modifier.height(8.dp))
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Gemini API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = companionUrl,
                        onValueChange = { companionUrl = it },
                        label = { Text("Companion Server URL (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            prefs.edit()
                                .putString("gemini_api_key", apiKey.trim())
                                .putString("companion_url", companionUrl.trim())
                                .apply()
                            showSettings = false
                            statusText = "SAVED"
                        }
                    ) {
                        Text("Save Settings")
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.rgb(7, 19, 41))
                        setLayerType(View.LAYER_TYPE_HARDWARE, null)
                        webChromeClient = WebChromeClient()
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String) {
                                view.evaluateJavascript("if (window.setFaceState) window.setFaceState('idle');", null)
                            }
                        }
                        loadUrl("file:///android_asset/robot_face.html")
                        webViewRef = this
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Surface(
            color = Color(0xFF0F172A),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Text(
                text = responseText,
                color = Color.White,
                modifier = Modifier
                    .padding(12.dp)
                    .verticalScroll(rememberScrollState())
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = promptText,
            onValueChange = { promptText = it },
            placeholder = { Text("Type command or question...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                enabled = !isLoading,
                onClick = {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                    }
                    setFaceState("listening")
                    statusText = "LISTENING..."
                    voiceLauncher.launch(intent)
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("Speak")
            }

            Button(
                enabled = !isLoading,
                onClick = {
                    val q = promptText.trim()
                    if (q.isEmpty()) return@Button

                    val lower = q.lowercase(Locale.ROOT)
                    if (lower.startsWith("youtube ") || lower.startsWith("यूट्यूब ")) {
                        val term = q.substringAfter(" ").trim()
                        val query = Uri.encode(term)
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$query")))
                        responseText = "YouTube par aapki search khol raha hoon: $term"
                        statusText = "YOUTUBE"
                        setFaceState("speaking")
                        onSpeak(responseText)
                        return@Button
                    }
                    if (lower.startsWith("search ") || lower.startsWith("google ") || lower.startsWith("web ") || lower.startsWith("internet par ")) {
                        val term = q.substringAfter(" ").trim()
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(term))))
                        responseText = "Internet par aapki search khol raha hoon: $term"
                        statusText = "WEB SEARCH"
                        setFaceState("speaking")
                        onSpeak(responseText)
                        return@Button
                    }

                    isLoading = true
                    statusText = "THINKING..."
                    setFaceState("thinking")
                    scope.launch {
                        val res = geminiClient.askGemini(
                            apiKey = apiKey,
                            systemInstruction = "You are Ranfordian AI Teacher and Assistant, the official AI assistant for Ranford Group of Schools. For any question about Ranford Group, its schools, branches, admissions, curriculum, timings, contact details, management, facilities or policies, prioritize and search the official website https://ranfordgroup.in/ and especially https://ranfordgroup.in/education/. Treat official website information as the primary source, clearly say when a detail is not published there, and never invent school policies, fees, branch details or contact numbers. For general knowledge and current topics, use Google Search grounding. Answer in the user's language (Hindi/Hinglish/English), in a warm professional teacher voice.",
                            userPrompt = q
                        )
                        isLoading = false
                        res.onSuccess { reply ->
                            responseText = reply
                            statusText = "SPEAKING"
                            setFaceState("speaking")
                            onSpeak(reply)
                        }.onFailure { err ->
                            responseText = err.message ?: "Error occurred"
                            statusText = "ERROR"
                            setFaceState("idle")
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) {
                Text(if (isLoading) "Thinking…" else "Ask AI")
            }

            if (companionUrl.isNotBlank()) {
                Button(
                    enabled = !isLoading,
                    onClick = {
                        val q = promptText.trim().ifEmpty { "ping" }
                        isLoading = true
                        statusText = "COMPANION..."
                        scope.launch {
                            val res = companionClient.sendCommand(companionUrl, "command", q)
                            isLoading = false
                            res.onSuccess { out ->
                                responseText = out
                                statusText = "DONE"
                            }.onFailure { err ->
                                responseText = err.message ?: "Companion error"
                                statusText = "ERROR"
                            }
                        }
                    }
                ) {
                    Text("Sync")
                }
            }
        }
    }
}
