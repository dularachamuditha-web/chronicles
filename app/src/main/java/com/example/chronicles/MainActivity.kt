package com.example.chronicles

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.Keep
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var speechRecognizer: SpeechRecognizer? = null
    private var pendingEnrollPin: String? = null
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var isWebViewLoaded = false
    private var isSelectingFile = false
    private var pendingSaveContent: String? = null

    private val prefs by lazy {
        getSharedPreferences("chronicle_sec", MODE_PRIVATE)
    }

    private val createDocumentLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        isSelectingFile = false
        if (uri != null && pendingSaveContent != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { os ->
                    os.write(pendingSaveContent!!.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, "Backup file saved to device!", Toast.LENGTH_LONG).show()
                evalJs("window.onBackupSaveSuccess && window.onBackupSaveSuccess()")
            } catch (_: Exception) {
                Toast.makeText(this, "Failed to save backup file", Toast.LENGTH_SHORT).show()
            }
        }
        pendingSaveContent = null
    }

    private val openDocumentLauncher = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        isSelectingFile = false
        if (uri != null) {
            try {
                val content = contentResolver.openInputStream(uri)?.use { isStream ->
                    isStream.readBytes().toString(Charsets.UTF_8)
                }
                if (!content.isNullOrEmpty()) {
                    evalJs("window.onBackupFileLoaded && window.onBackupFileLoaded('${escapeJs(content)}')")
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Failed to read backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        isSelectingFile = true
        webView.postDelayed({
            isSelectingFile = false
            evalJs("if(window.setIsPickingFile){ window.setIsPickingFile(false); }")
        }, 1500)

        if (filePathCallback == null) return@registerForActivityResult
        val uris = if (result.resultCode == RESULT_OK && result.data != null) {
            val data = result.data
            if (data?.clipData != null) {
                val count = data.clipData!!.itemCount
                val list = mutableListOf<Uri>()
                for (i in 0 until count) {
                    list.add(data.clipData!!.getItemAt(i).uri)
                }
                list.toTypedArray()
            } else if (data?.data != null) {
                arrayOf(data.data!!)
            } else null
        } else null

        filePathCallback?.onReceiveValue(uris)
        filePathCallback = null
    }

    private val requestPermissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val micGranted = permissions[Manifest.permission.RECORD_AUDIO] ?: false
            if (!micGranted && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                notifyJsSpeechStatus("idle")
                notifyJsSpeechError("Microphone permission denied.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        setupWebView()
        checkAndRequestPermissions()
    }

    private fun checkAndRequestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (permissionsToRequest.isNotEmpty()) {
            requestPermissionsLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
        }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                isWebViewLoaded = true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                Log.d("ChronicleJS", "${consoleMessage?.message()} -- From line ${consoleMessage?.lineNumber()} of ${consoleMessage?.sourceId()}")
                return true
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                this@MainActivity.isSelectingFile = true
                evalJs("if(window.setIsPickingFile){ window.setIsPickingFile(true); }")

                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }

                try {
                    filePickerLauncher.launch(Intent.createChooser(intent, "Select Picture"))
                } catch (_: Exception) {
                    this@MainActivity.filePathCallback?.onReceiveValue(null)
                    this@MainActivity.filePathCallback = null
                    this@MainActivity.isSelectingFile = false
                    evalJs("if(window.setIsPickingFile){ window.setIsPickingFile(false); }")
                    return false
                }
                return true
            }
        }

        webView.addJavascriptInterface(WebAppInterface(), "Android")
        webView.loadUrl("file:///android_asset/chronicle.html")
    }

    override fun onPause() {
        super.onPause()
        if (isWebViewLoaded && !isSelectingFile) {
            evalJs("if(window.lock){ window.lock(); }")
        }
    }

    override fun onStop() {
        super.onStop()
        if (isWebViewLoaded && !isSelectingFile) {
            evalJs("if(window.lock){ window.lock(); }")
        }
    }

    override fun onResume() {
        super.onResume()
        if (isWebViewLoaded && !isSelectingFile) {
            evalJs("if(window.lock){ window.lock(); }")
        }
    }

    private fun isBiometricHardwareAvailable(): Boolean {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        return biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun promptBiometricAuthentication() {
        runOnUiThread {
            val executor = ContextCompat.getMainExecutor(this)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val savedPin = prefs.getString("bio_pin", null)
                    if (!savedPin.isNullOrEmpty()) {
                        evalJs("window.onBiometricUnlocked('${escapeJs(savedPin)}')")
                    } else {
                        evalJs("window.onBiometricError('No PIN enrolled for fingerprint unlock.')")
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    evalJs("window.onBiometricError('${escapeJs(errString.toString())}')")
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    evalJs("window.onBiometricError('Fingerprint not recognized. Try again.')")
                }
            }

            val biometricPrompt = BiometricPrompt(this, executor, callback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Unlock Chronicle")
                .setSubtitle("Confirm fingerprint to unlock journal")
                .setNegativeButtonText("Use PIN")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()

            biometricPrompt.authenticate(promptInfo)
        }
    }

    private fun promptBiometricEnrollment(pinToEnroll: String) {
        runOnUiThread {
            pendingEnrollPin = pinToEnroll
            val executor = ContextCompat.getMainExecutor(this)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val pin = pendingEnrollPin
                    if (!pin.isNullOrEmpty()) {
                        prefs.edit { putString("bio_pin", pin) }
                        evalJs("window.onBiometricEnrolled(true, 'Fingerprint unlock enabled.')")
                    } else {
                        evalJs("window.onBiometricEnrolled(false, 'Failed to save PIN.')")
                    }
                    pendingEnrollPin = null
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    evalJs("window.onBiometricEnrolled(false, '${escapeJs(errString.toString())}')")
                    pendingEnrollPin = null
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    evalJs("window.onBiometricEnrolled(false, 'Fingerprint not recognized.')")
                }
            }

            val biometricPrompt = BiometricPrompt(this, executor, callback)
            val promptInfo = BiometricPrompt.PromptInfo.Builder()
                .setTitle("Enable Fingerprint Unlock")
                .setSubtitle("Authenticate with your fingerprint to confirm")
                .setNegativeButtonText("Cancel")
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.BIOMETRIC_WEAK)
                .build()

            biometricPrompt.authenticate(promptInfo)
        }
    }

    private fun startVoiceTyping() {
        runOnUiThread {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                checkAndRequestPermissions()
            } else {
                startSpeechRecognitionInternal()
            }
        }
    }

    private fun startSpeechRecognitionInternal() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "Speech recognition is not available on this device", Toast.LENGTH_SHORT).show()
            notifyJsSpeechError("Speech recognition unavailable.")
            return
        }

        stopVoiceTypingInternal()

        val isOfflineAvailable = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                SpeechRecognizer.isOnDeviceRecognitionAvailable(this)

        speechRecognizer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && isOfflineAvailable) {
            SpeechRecognizer.createOnDeviceSpeechRecognizer(this)
        } else {
            SpeechRecognizer.createSpeechRecognizer(this)
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                notifyJsSpeechStatus("listening")
            }

            override fun onBeginningOfSpeech() {
                notifyJsSpeechStatus("listening")
            }

            override fun onRmsChanged(rmsdB: Float) {}

            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                notifyJsSpeechStatus("processing")
            }

            override fun onError(error: Int) {
                val errorMsg = when (error) {
                    SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
                    SpeechRecognizer.ERROR_CLIENT -> "Client side error"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Insufficient permissions"
                    SpeechRecognizer.ERROR_NETWORK -> "Network error"
                    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network timeout"
                    SpeechRecognizer.ERROR_NO_MATCH -> "No speech recognized"
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
                    SpeechRecognizer.ERROR_SERVER -> "Server error"
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input"
                    else -> "Speech recognition error"
                }
                notifyJsSpeechStatus("idle")
                notifyJsSpeechError(errorMsg)
            }

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    notifyJsSpeechResult(matches[0], isFinal = true)
                }
                notifyJsSpeechStatus("idle")
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                if (!matches.isNullOrEmpty()) {
                    notifyJsSpeechResult(matches[0], isFinal = false)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        speechRecognizer?.startListening(intent)
        notifyJsSpeechStatus("listening")
    }

    private fun stopVoiceTypingInternal() {
        speechRecognizer?.stopListening()
        speechRecognizer?.destroy()
        speechRecognizer = null
        notifyJsSpeechStatus("idle")
    }

    private fun notifyJsSpeechStatus(status: String) {
        evalJs("window.onSpeechStatus && window.onSpeechStatus('${escapeJs(status)}')")
    }

    private fun notifyJsSpeechResult(text: String, isFinal: Boolean) {
        evalJs("window.onSpeechResult && window.onSpeechResult('${escapeJs(text)}', $isFinal)")
    }

    private fun notifyJsSpeechError(msg: String) {
        evalJs("window.onSpeechError && window.onSpeechError('${escapeJs(msg)}')")
    }

    private fun triggerVibration(milliseconds: Long) {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = getSystemService(VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as Vibrator
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(milliseconds, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(milliseconds)
        }
    }

    private fun evalJs(script: String) {
        runOnUiThread {
            webView.evaluateJavascript(script, null)
        }
    }

    private fun escapeJs(text: String): String {
        return text.replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
    }

    override fun onDestroy() {
        stopVoiceTypingInternal()
        super.onDestroy()
    }

    @Keep
    @Suppress("unused")
    inner class WebAppInterface {
        @JavascriptInterface
        fun saveBackupFile(content: String, fileName: String) {
            runOnUiThread {
                this@MainActivity.isSelectingFile = true
                this@MainActivity.pendingSaveContent = content
                this@MainActivity.createDocumentLauncher.launch(fileName)
            }
        }

        @JavascriptInterface
        fun pickBackupFile() {
            runOnUiThread {
                this@MainActivity.isSelectingFile = true
                this@MainActivity.openDocumentLauncher.launch("*/*")
            }
        }

        @JavascriptInterface
        fun setIsPickingFile(picking: Boolean) {
            this@MainActivity.isSelectingFile = picking
        }

        @JavascriptInterface
        fun isBiometricAvailable(): Boolean {
            return isBiometricHardwareAvailable()
        }

        @JavascriptInterface
        fun hasStoredBiometricPin(): Boolean {
            return !prefs.getString("bio_pin", null).isNullOrEmpty()
        }

        @JavascriptInterface
        fun authenticateBiometric() {
            promptBiometricAuthentication()
        }

        @JavascriptInterface
        fun enrollBiometric(pin: String) {
            promptBiometricEnrollment(pin)
        }

        @JavascriptInterface
        fun clearBiometric() {
            prefs.edit { remove("bio_pin") }
        }

        @JavascriptInterface
        fun isVoiceTypingAvailable(): Boolean {
            return SpeechRecognizer.isRecognitionAvailable(this@MainActivity)
        }

        @JavascriptInterface
        fun startVoiceTyping() {
            this@MainActivity.startVoiceTyping()
        }

        @JavascriptInterface
        fun stopVoiceTyping() {
            runOnUiThread {
                stopVoiceTypingInternal()
            }
        }

        @JavascriptInterface
        fun vibrate(milliseconds: Long) {
            triggerVibration(milliseconds)
        }

        @JavascriptInterface
        fun scheduleReminder(id: Int, title: String, message: String, hour: Int, minute: Int) {
            ReminderManager.scheduleReminder(this@MainActivity, id, title, message, hour, minute)
        }

        @JavascriptInterface
        fun cancelReminder(id: Int) {
            ReminderManager.cancelReminder(this@MainActivity, id)
        }
    }
}
