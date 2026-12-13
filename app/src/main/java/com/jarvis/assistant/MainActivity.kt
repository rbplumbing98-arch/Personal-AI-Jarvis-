package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.security.MessageDigest
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ArrayAdapter
import android.widget.Spinner
import android.widget.ScrollView
import android.widget.TextView
import java.util.Calendar
import java.util.Date
import java.text.SimpleDateFormat
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject
import kotlinx.coroutines.launch

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var brain: Brain
    private lateinit var hud: AureliaView
    private lateinit var status: TextView
    private lateinit var caption: TextView
    private lateinit var you: TextView
    private lateinit var voiceStatus: TextView
    private var eventFeed: TextView? = null
    private var voice: VoiceInput? = null
    private val uiHandler = Handler(Looper.getMainLooper())
    private var clockView: TextView? = null
    private var weatherView: TextView? = null
    private val clockTick = object : Runnable {
        override fun run() {
            clockView?.text = SimpleDateFormat("EEEE, d MMM yyyy\nh:mm:ss a", Locale.UK).format(Date())
            uiHandler.postDelayed(this, 1000L)
        }
    }

    private val MODEL_PICK_REQUEST = 702
    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        brain = Brain(this, store)
        brain.onStage = { text -> if (::status.isInitialized) status.text = text }
        Speaker.onInitFailed = {
            runOnUiThread {
                if (::caption.isInitialized) caption.text =
                    "My voice engine did not start, sir. Install or enable Google Speech Services (text-to-speech) in Android settings, then reopen me."
            }
        }
        Speaker.onVoiceError = { message ->
            runOnUiThread { if (::voiceStatus.isInitialized) voiceStatus.text = "VOICE ISSUE • $message" }
        }
        Speaker.onVoiceStatus = { message ->
            runOnUiThread { if (::voiceStatus.isInitialized) voiceStatus.text = "VOICE SYSTEM • $message" }
        }
        Speaker.init(this)

        val gold = Color.parseColor("#D9A441")
        val light = Color.parseColor("#F5DDA5")
        val muted = Color.parseColor("#B9AE96")
        val gold = Color.parseColor("#E5B454"); val light = Color.parseColor("#F7E6BD"); val muted = Color.parseColor("#B9AE96")
        val dark = Color.parseColor("#080705")
        fun box(fill: String, line: String) = GradientDrawable().apply { setColor(Color.parseColor(fill)); setStroke(px(1), Color.parseColor(line)); cornerRadius = px(16).toFloat() }
        fun label(t: String, size: Float, color: Int) = TextView(this).apply { text = t; textSize = size; setTextColor(color) }
        fun button(t: String, fg: Int, bg: GradientDrawable?, action: () -> Unit) = Button(this).apply {
            text = t; textSize = 14f; isAllCaps = false; setTextColor(fg); stateListAnimator = null
            if (bg == null) setBackgroundColor(Color.TRANSPARENT) else background = bg
            setOnClickListener { action() }
        }
        fun line(vararg views: View) = LinearLayout(this).apply {
            views.forEachIndexed { n, v -> addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (n > 0) marginStart = px(10) }) }
        }
        fun card(title: String, body: TextView) = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = box("#131009", "#8A6A2C"); setPadding(px(14), px(12), px(14), px(12))
            addView(label(title, 12f, gold)); addView(body)
        }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(18), px(12), px(18), px(8)) }
        fun put(v: View, height: Int = ViewGroup.LayoutParams.WRAP_CONTENT) =
            content.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).apply { bottomMargin = px(12) })

        val hourNow = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val hello = if (hourNow < 12) "Good morning" else if (hourNow < 18) "Good afternoon" else "Good evening"
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(label("JARVIS", 22f, gold).apply { letterSpacing = 0.2f })
        brand.addView(label("$hello, ${store.name.ifBlank { "sir" }}", 13f, muted))
        status = label("● READY", 11f, gold)
        val top = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(brand, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        top.addView(status)
        top.addView(button("☰", gold, null) { showControlMenu() }.apply { textSize = 22f; contentDescription = "Menu" }, LinearLayout.LayoutParams(px(52), px(52)))
        put(top)

        hud = AureliaView(this)
        weatherView = label("Connecting…", 14f, light)
        clockView = label("Loading…", 14f, light)
        put(line(card("Weather", weatherView!!), card("Time", clockView!!)))
        val saved = getSharedPreferences("jarvis", MODE_PRIVATE).getString("last_reminder", null)
        put(card("Last reminder set", label(saved ?: "None yet. Say: remind me at 4 to call.", 18f, light).apply { tag = "reminder" }))

        caption = label("", 16f, light).apply { minLines = 2 }
        you = label("", 12f, muted)
        voiceStatus = label("", 11f, muted)
        val reply = card("Last reply", caption)
        reply.addView(you); reply.addView(voiceStatus)
        reply.addView(button("■ Stop audio", gold, null) { Speaker.stop(); hud.mode = 0; status.text = "● READY" })
        put(reply)
        put(line(button("Read messages", gold, box("#131009", "#8A6A2C")) { ask("read my messages") },
            button("My notes", gold, box("#131009", "#8A6A2C")) { ask("show my notes") }), px(54))
        put(line(button("Navigate home", gold, box("#131009", "#8A6A2C")) { ask("navigate home") },
            button("Play music", gold, box("#131009", "#8A6A2C")) { ask("play music") }), px(54))
        weatherView?.let { refreshWeather(it) }
        clockTick.run()

        val input = EditText(this).apply {
            hint = "Type a command…"; setHintTextColor(muted); setTextColor(light); textSize = 15f
            isSingleLine = true; imeOptions = EditorInfo.IME_ACTION_SEND
            background = box("#11100D", "#8A6A2C"); setPadding(px(14), 0, px(14), 0)
            setOnEditorActionListener { v, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) { val t = v.text.toString(); v.text = ""; ask(t); true } else false
            }
        }
        val talkRow = LinearLayout(this).apply { setPadding(px(18), px(4), px(18), px(8)) }
        talkRow.addView(input, LinearLayout.LayoutParams(0, px(56), 1f))
        talkRow.addView(button("Talk", dark, box("#E5B454", "#E5B454")) { micTapped() }, LinearLayout.LayoutParams(px(96), px(56)).apply { marginStart = px(10) })
        val nav = line(button("Home", light, box("#38270D", "#38270D")) { show("At your service, sir.") },
            button("Memory", muted, null) { openMemoryManager() }, button("Settings", muted, null) { openSettings() })
        nav.setPadding(px(18), 0, px(18), px(8))

        val shell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(dark); fitsSystemWindows = true }
        shell.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        shell.addView(talkRow)
        shell.addView(nav, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(60)))
        setContentView(shell)

        Speaker.onState = { on ->
            runOnUiThread { hud.mode = if (on) 2 else 0; status.text = if (on) "● SPEAKING" else "● READY" }
        }
        voice = VoiceInput(
            this,
            { t -> runOnUiThread { ask(t) } },
            { on -> runOnUiThread { hud.mode = if (on) 1 else 0; status.text = if (on) "● LISTENING" else "● READY" } },
            { msg -> runOnUiThread { show(msg) } },
            { runOnUiThread { openSpeechDialog() } }
        )

        show("$hello, ${store.name.ifBlank { "sir" }}. All systems are online. How may I help?")
    }


    private fun showControlMenu() {
        val items = arrayOf("AI Models", "Memory Centre", "CastPlay  •  Cast to TV", "Music & Spotify", "Voice settings",
            "General settings", "Diagnostics", "Connections", "System tools", "Check for updates",
            "Clear conversation context")
        AlertDialog.Builder(this)
            .setTitle("J.A.R.V.I.S.  /  CONTROL MENU")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> openModelManager()
                    1 -> openMemoryManager()
                    2 -> startActivity(Intent(this, CastPlayActivity::class.java))
                    3 -> ask("play music")
                    4, 5, 7 -> openSettings()
                    6 -> showDiagnostics()
                    8 -> startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
                    9 -> checkForUpdates()
                    10 -> clearConversationContext()
                }
            }
            .setNegativeButton("CLOSE", null).show()
    }

    private fun clearConversationContext() {
        AlertDialog.Builder(this)
            .setTitle("CLEAR CONVERSATION CONTEXT?")
            .setMessage("This clears JARVIS's recent chat history and response cache. Saved Memory Centre entries, API keys, voice settings and other app data will remain.")
            .setPositiveButton("CLEAR") { _, _ ->
                store.clearConversation()
                show("Recent conversation context cleared. Your saved memories remain intact.")
            }
            .setNegativeButton("KEEP", null)
            .show()
    }

    private fun openMemoryManager() {
        val entries = store.memories()
        val labels = entries.map { "[${it.category}]  ${it.text}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("J.A.R.V.I.S.  /  MEMORY MANAGER")
            .setItems(labels) { _, which -> editMemory(entries[which]) }
            .setPositiveButton("＋ ADD MEMORY") { _, _ -> editMemory(null) }
            .setNeutralButton("ABOUT MEMORY") { _, _ ->
                AlertDialog.Builder(this).setTitle("YOUR PRIVATE MEMORY")
                    .setMessage("Memories are stored locally in JARVIS app storage. Add facts, preferences, people, work details or instructions. Select an entry to edit it. Memories from older versions are also displayed.")
                    .setPositiveButton("GOT IT", null).show()
            }
            .setNegativeButton("CLOSE", null).show()
    }

    private fun editMemory(existing: Store.MemoryEntry?) {
        val categories = arrayOf("Personal", "Family", "Work", "Preferences", "Projects", "Instructions", "Notes")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(8), px(20), px(4)) }
        val category = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, categories)
            val selected = categories.indexOf(existing?.category ?: "Personal")
            setSelection(if (selected >= 0) selected else 0)
        }
        val value = EditText(this).apply {
            hint = "What should JARVIS remember?"; setText(existing?.text.orEmpty())
            minLines = 3; maxLines = 6; gravity = Gravity.TOP
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        }
        box.addView(TextView(this).apply { text = "CATEGORY"; textSize = 10f; setTextColor(Color.parseColor("#D9A441")) })
        box.addView(category)
        box.addView(TextView(this).apply { text = "MEMORY"; textSize = 10f; setTextColor(Color.parseColor("#D9A441")); setPadding(0, px(10), 0, 0) })
        box.addView(value)
        val builder = AlertDialog.Builder(this).setTitle(if (existing == null) "ADD MEMORY" else "EDIT MEMORY").setView(box).setPositiveButton("SAVE", null).setNegativeButton("CANCEL", null)
        if (existing != null && !existing.id.startsWith("legacy-")) builder.setNeutralButton("DELETE", null)
        val dialog = builder.create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val text = value.text.toString().trim()
                if (text.isBlank()) { value.error = "Enter something for JARVIS to remember"; return@setOnClickListener }
                store.saveMemory(existing?.id, category.selectedItem.toString(), text)
                dialog.dismiss(); openMemoryManager()
            }
            if (existing != null && !existing.id.startsWith("legacy-")) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                    AlertDialog.Builder(this).setTitle("Delete this memory?").setMessage("This removes the selected entry from JARVIS memory.")
                        .setNegativeButton("KEEP", null).setPositiveButton("DELETE") { _, _ ->
                            store.deleteMemory(existing.id); dialog.dismiss(); openMemoryManager()
                        }.show()
                }
            }
        }
        dialog.show()
    }
    private fun showDiagnostics() {
        val manager = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val active = manager.activeNetwork
        val capabilities = active?.let { manager.getNetworkCapabilities(it) }
        val networkValidated = capabilities?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val localModel = LocalAi.hasModel(this)
        val onlineAi = store.qwenApiKey.isNotBlank() || store.nvidiaApiKey.isNotBlank() || store.apiKey.isNotBlank()
        val notificationListeners = android.provider.Settings.Secure.getString(contentResolver, "enabled_notification_listeners").orEmpty()
        val notificationAccess = notificationListeners.contains(packageName)
        val checks = SystemDiagnostics.evaluate(SystemDiagnostics.Inputs(
            networkValidated = networkValidated,
            onlineAiConfigured = onlineAi,
            localModelValid = localModel,
            onlineVoiceConfigured = store.elevenKey.isNotBlank() && store.voiceId.isNotBlank(),
            offlineVoiceReady = Speaker.isOfflineVoiceReady(),
            microphonePermission = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
            notificationAccess = notificationAccess
        ))
        val overall = SystemDiagnostics.overall(checks)
        val report = checks.joinToString("\n") { "${it.state}  •  ${it.name}: ${it.detail}" } +
            "\n\nAI mode: ${store.aiProvider.uppercase(Locale.ROOT)}" +
            "\nQwen model: ${store.qwenModel}" +
            "\nOffline GGUF: ${if (localModel) "Valid file signature and size" else "Not installed / invalid"}" +
            "\nSaved memories: ${store.memories().size}" +
            "\nRecent chat turns: ${store.conversation().size}"
        AlertDialog.Builder(this).setTitle("SYSTEM SELF-TEST • ${overall.name}")
            .setMessage(report)
            .setPositiveButton("CLOSE", null)
            .setNeutralButton("SETTINGS") { _, _ -> openSettings() }.show()
    }
    private fun checkForUpdates() {
        status.text = "● CHECKING"
        Thread {
            var connection: HttpURLConnection? = null
            try {
                connection = URL("https://api.github.com/repos/rbplumbing98-arch/Personal-AI-Jarvis-/releases/latest")
                    .openConnection() as HttpURLConnection
                connection.connectTimeout = 12000
                connection.readTimeout = 12000
                connection.requestMethod = "GET"
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                    throw IllegalStateException("No published update is available yet.")
                }
                val release = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val tag = release.optString("tag_name")
                val releaseUrl = release.optString("html_url")
                val latestCode = tag.substringAfterLast('-').toLongOrNull() ?: 0L
                val installedCode = if (Build.VERSION.SDK_INT >= 28) {
                    packageManager.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES).longVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
                }
                val assets = release.optJSONArray("assets")
                var apkUrl: String? = null
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        if (asset.optString("name").endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url")
                            break
                        }
                    }
                }
                val downloadUrl = apkUrl
                runOnUiThread {
                    status.text = "● READY"
                    if (latestCode > installedCode && !downloadUrl.isNullOrBlank()) {
                        AlertDialog.Builder(this)
                            .setTitle("J.A.R.V.I.S. update available")
                            .setMessage("Build $latestCode is available. JARVIS will download it and verify the package identity and signing certificate before opening Android's installer. Your current app will not be changed if verification fails.")
                            .setPositiveButton("VERIFY UPDATE") { _, _ -> downloadAndVerifyUpdate(downloadUrl, releaseUrl) }
                            .setNegativeButton("LATER", null)
                            .show()
                    } else {
                        AlertDialog.Builder(this)
                            .setTitle("J.A.R.V.I.S. updates")
                            .setMessage(if (latestCode > 0L) "You are running the latest published build." else "No published build number could be read.")
                            .setPositiveButton("OK", null)
                            .setNeutralButton("RELEASE PAGE") { _, _ ->
                                if (releaseUrl.isNotBlank()) startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl)))
                            }
                            .show()
                    }
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "● READY"
                    AlertDialog.Builder(this).setTitle("Update check unavailable")
                        .setMessage(e.message ?: "Please try again later.")
                        .setPositiveButton("OK", null).show()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun signingDigests(info: android.content.pm.PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return emptySet()
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        }.toSet()
    }

    private fun downloadAndVerifyUpdate(downloadUrl: String, releaseUrl: String) {
        status.text = "● DOWNLOADING"
        eventFeed?.text = "SECURE UPDATE\nDOWNLOADING RELEASE APK"
        Thread {
            var connection: HttpURLConnection? = null
            var updateFile: File? = null
            try {
                val folder = File(cacheDir, "updates").apply { if (!exists() && !mkdirs()) throw IllegalStateException("Could not create update cache.") }
                updateFile = File(folder, "jarvis-update.apk")
                connection = URL(downloadUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 45000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("Accept", "application/vnd.android.package-archive")
                if (connection.responseCode !in 200..299) throw IllegalStateException("APK download failed (HTTP ${connection.responseCode}).")
                val length = connection.contentLengthLong
                if (length > 250L * 1024L * 1024L) throw IllegalStateException("The update is larger than the allowed 250 MB limit.")
                connection.inputStream.use { input ->
                    updateFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            total += count
                            if (total > 250L * 1024L * 1024L) throw IllegalStateException("The update exceeded the 250 MB safety limit.")
                            output.write(buffer, 0, count)
                        }
                    }
                }
                if (!updateFile.isFile || updateFile.length() < 1_000_000L) throw IllegalStateException("The downloaded APK is incomplete.")
                val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
                val archive = packageManager.getPackageArchiveInfo(updateFile.absolutePath, flags)
                    ?: throw IllegalStateException("Android could not read the downloaded APK.")
                if (archive.packageName != packageName) throw IllegalStateException("Update blocked: the APK belongs to a different application.")
                val currentInfo = packageManager.getPackageInfo(packageName, flags)
                val currentSignatures = signingDigests(currentInfo)
                val updateSignatures = signingDigests(archive)
                if (currentSignatures.isEmpty() || updateSignatures.isEmpty() || currentSignatures != updateSignatures) {
                    updateFile.delete()
                    throw IllegalStateException("UPDATE BLOCKED FOR YOUR PROTECTION. The APK signing certificate does not match the app installed on this phone. Your existing JARVIS app and its data have not been touched. A permanent signing key must be configured before in-place updates can work.")
                }
                val currentVersion = if (Build.VERSION.SDK_INT >= 28) currentInfo.longVersionCode else currentInfo.versionCode.toLong()
                val updateVersion = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
                if (updateVersion <= currentVersion) throw IllegalStateException("The downloaded APK is not newer than the installed version.")
                runOnUiThread {
                    status.text = "● READY"
                    eventFeed?.text = "UPDATE VERIFIED\nSIGNATURE MATCHED • BUILD $updateVersion"
                    AlertDialog.Builder(this)
                        .setTitle("Update verified")
                        .setMessage("The APK belongs to J.A.R.V.I.S. and its signing certificate matches this installation. Android will now ask you to confirm the update.")
                        .setPositiveButton("INSTALL") { _, _ -> installVerifiedUpdate(updateFile) }
                        .setNegativeButton("NOT NOW", null)
                        .show()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = "● READY"
                    eventFeed?.text = "UPDATE CHECK\nINSTALLATION SAFETY CHECK"
                    AlertDialog.Builder(this).setTitle("Update not installed")
                        .setMessage(e.message ?: "The update could not be verified. Your current app remains unchanged.")
                        .setPositiveButton("OK", null)
                        .setNeutralButton("RELEASE PAGE") { _, _ -> startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(releaseUrl))) }
                        .show()
                }
            } finally {
                connection?.disconnect()
            }
        }.start()
    }

    private fun installVerifiedUpdate(file: File?) {
        if (file == null || !file.isFile) {
            show("The verified update file is no longer available. Please check for updates again.")
            return
        }
        if (Build.VERSION.SDK_INT >= 26 && !packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(this).setTitle("Allow JARVIS updates")
                .setMessage("Android needs your permission to install updates downloaded from the JARVIS release page. Enable 'Allow from this source', return to JARVIS, and check for updates again.")
                .setPositiveButton("OPEN ANDROID SETTING") { _, _ ->
                    startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
                }
                .setNegativeButton("CANCEL", null).show()
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val install = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(install)
        } catch (e: Exception) {
            show("Android could not open the verified installer: " + (e.message ?: "unknown error"))
        }
    }

    private fun refreshWeather(target: TextView) {
        Thread {
            var result = "Weather feed unavailable\nCheck your internet connection"
            var connection: HttpURLConnection? = null
            try {
                var lat = -25.8601
                var lon = 28.1878
                val area = store.area
                if (area.isNotBlank()) {
                    val geo = JSONObject(java.net.URL("https://geocoding-api.open-meteo.com/v1/search?count=1&name=" + java.net.URLEncoder.encode(area, "UTF-8")).readText())
                    geo.optJSONArray("results")?.optJSONObject(0)?.let { lat = it.getDouble("latitude"); lon = it.getDouble("longitude") }
                }
                val endpoint = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,apparent_temperature,weather_code,wind_speed_10m&timezone=auto"
                connection = URL(endpoint).openConnection() as HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                val data = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val current = data.getJSONObject("current")
                val temperature = current.optDouble("temperature_2m")
                val feels = current.optDouble("apparent_temperature")
                val humidity = current.optInt("relative_humidity_2m")
                val wind = current.optDouble("wind_speed_10m")
                val code = current.optInt("weather_code")
                val condition = when (code) {
                    0 -> "Clear sky"
                    1 -> "Mainly clear"
                    2 -> "Partly cloudy"
                    3 -> "Overcast"
                    45, 48 -> "Foggy"
                    51, 53, 55 -> "Drizzle"
                    56, 57 -> "Freezing drizzle"
                    61, 63, 65 -> "Rain"
                    66, 67 -> "Freezing rain"
                    71, 73, 75, 77 -> "Snow"
                    80, 81, 82 -> "Rain showers"
                    85, 86 -> "Snow showers"
                    95, 96, 99 -> "Thunderstorms"
                    else -> "Current conditions"
                }
                result = String.format(Locale.UK, "%.1f°C • %s\nFeels %.1f°C • Humidity %d%%\nWind %.0f km/h", temperature, condition, feels, humidity, wind)
            } catch (_: Exception) {
            } finally {
                connection?.disconnect()
            }
            runOnUiThread { target.text = result }
        }.start()
    }

    private fun show(text: String) {
        caption.text = text
        eventFeed?.text = "JARVIS RESPONSE\n" + text.take(115)
        Speaker.say(text)
    }

    override fun onResume() {
        super.onResume()
        getSharedPreferences("jarvis", MODE_PRIVATE).getString("last_reminder", null)?.let {
            window.decorView.findViewWithTag<TextView>("reminder")?.text = it
        }
    }

    private fun ask(t: String) {
        if (t.isBlank()) return
        you.text = "You: $t"
        eventFeed?.text = "PROCESSING REQUEST\n" + t.take(100)
        hud.mode = 3
        status.text = "● THINKING"
        brain.handle(t) { show(it) }
    }

    private val SPEECH_REQUEST = 7701

    private fun openSpeechDialog() {
        val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Speak to Jarvis")
        try {
            startActivityForResult(intent, SPEECH_REQUEST)
        } catch (_: android.content.ActivityNotFoundException) {
            show("This phone has no speech service, sir. Install or enable the Google app.")
        }
    }

    private fun micTapped() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        } else {
            Speaker.stop()
            voice?.start()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            voice?.start()
        } else {
            show("I need microphone permission to hear you, sir. You can still type.")
        }
    }


    private fun panel(title: String, body: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(12), px(12), px(10), px(12))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#100E0A"))
                setStroke(px(1), Color.parseColor("#6B5126"))
                cornerRadius = px(10).toFloat()
            }
        }
        card.addView(TextView(this).apply {
            text = title; textSize = 9f; letterSpacing = 0.16f; typeface = android.graphics.Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#E2B65F"))
        })
        card.addView(TextView(this).apply {
            text = body; textSize = 11f; setTextColor(Color.parseColor("#E0D4BA")); setLineSpacing(px(3).toFloat(), 1f)
            setPadding(0, px(6), 0, 0)
        })
        return card
    }

    private fun openModelManager() {
        val ready = LocalAi.hasModel(this)
        val message = if (ready) {
            "OFFLINE BRAIN READY\nQwen2.5 3B Q4_K_M GGUF is installed on this phone. JARVIS can answer without internet or API keys.\n\nYou can also import another compatible .gguf model."
        } else {
            "OFFLINE BRAIN NOT INSTALLED\nDownload the recommended Qwen2.5 3B Q4_K_M GGUF model (${LocalAi.MODEL_SIZE_LABEL}) over Wi-Fi, or import a GGUF file you already have.\n\nThe model is stored privately on this phone and is not included in app updates."
        }
        AlertDialog.Builder(this)
            .setTitle("J.A.R.V.I.S. • LOCAL AI MODELS")
            .setMessage(message)
            .setPositiveButton(if (ready) "MODEL INSTALLED" else "DOWNLOAD MODEL") { _, _ ->
                if (!ready) {
                    try {
                        LocalAi.startDownload(this)
                        show("Offline brain download started. Android will show a notification when it is complete.")
                    } catch (e: Exception) {
                        show("I could not start the model download: " + (e.message ?: "unknown error"))
                    }
                }
            }
            .setNeutralButton("IMPORT GGUF") { _, _ ->
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                startActivityForResult(intent, MODEL_PICK_REQUEST)
            }
            .setNegativeButton(if (ready) "REMOVE MODEL" else "CLOSE") { _, _ ->
                if (ready) {
                    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                        LocalAi.removeModel(this@MainActivity)
                        runOnUiThread { show("Offline model removed from this phone.") }
                    }
                }
            }
            .show()
    }

    @Deprecated("Deprecated in Android API; retained for this Activity-based app.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == SPEECH_REQUEST) {
            val heard = data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (resultCode == RESULT_OK && !heard.isNullOrBlank()) ask(heard)
            else show("I did not catch that, sir.")
            return
        }
        if (requestCode == MODEL_PICK_REQUEST && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            status.text = "● IMPORTING MODEL"
            Thread {
                try {
                    LocalAi.importModel(this, uri)
                    runOnUiThread { status.text = "ONLINE"; show("GGUF model imported successfully. The offline brain is ready.") }
                } catch (e: Exception) {
                    runOnUiThread { status.text = "ONLINE"; show("Model import failed: " + (e.message ?: "invalid file")) }
                }
            }.start()
        }
    }

    private fun openSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(8), px(20), px(8)) }
        fun field(hint: String, value: String, secret: Boolean = false): EditText {
            val e = EditText(this)
            e.hint = hint
            e.setText(value)
            if (secret) e.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            box.addView(e)
            return e
        }
        val name = field("Your name", store.name)
        val area = field("Location area", store.area)
        val provider = field("AI mode: hybrid (Qwen online + offline), local, qwen, nvidia or anthropic", store.aiProvider)
        val qwenKey = field("QwenCloud API key (encrypted on this device)", store.qwenApiKey, true)
        val qwenModel = field("Qwen model ID", store.qwenModel)
        val qwenBaseUrl = field("Qwen API base URL (must match key region)", store.qwenBaseUrl)
        val key = field("Anthropic API key (optional backup)", store.apiKey, true)
        val nvidiaKey = field("NVIDIA NIM API key (optional backup)", store.nvidiaApiKey, true)
        val nvidiaModel = field("NVIDIA model ID", store.nvidiaModel)
        val anthropicModel = field("Anthropic model ID", store.anthropicModel)
        val elKey = field("ElevenLabs API key (Jarvis voice)", store.elevenKey, true)
        val vid = field("ElevenLabs voice ID", store.voiceId)
        val browseVoices = Button(this).apply {
            text = "FIND BRITISH FEMININE VOICES"
            setOnClickListener {
                val apiKey = elKey.text.toString().trim()
                if (apiKey.isBlank()) {
                    show("Enter your ElevenLabs API key first, then tap Find British Feminine Voices.")
                    return@setOnClickListener
                }
                store.elevenKey = apiKey
                text = "SEARCHING ELEVENLABS VOICES…"
                isEnabled = false
                Thread {
                    var failure: String? = null
                    val choices = try {
                        val connection = (URL("https://api.elevenlabs.io/v2/voices?accent=british&gender=male&language=en&page_size=100&sort=name&sort_direction=asc")
                            .openConnection() as HttpURLConnection).apply {
                            requestMethod = "GET"
                            connectTimeout = 12000
                            readTimeout = 20000
                            setRequestProperty("xi-api-key", apiKey)
                            setRequestProperty("Accept", "application/json")
                        }
                        try {
                            val code = connection.responseCode
                            if (code !in 200..299) {
                                val detail = try { connection.errorStream?.bufferedReader()?.readText()?.take(180) } catch (_: Exception) { null }
                                throw java.io.IOException("ElevenLabs HTTP $code. ${detail ?: "Check API key and account access."}")
                            }
                            val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                            val voices = json.optJSONArray("voices") ?: org.json.JSONArray()
                            (0 until voices.length()).mapNotNull { index ->
                                val voice = voices.optJSONObject(index) ?: return@mapNotNull null
                                val id = voice.optString("voice_id")
                                val name = voice.optString("name")
                                if (id.isBlank() || name.isBlank()) null else id to name
                            }.distinctBy { it.first }
                        } finally { connection.disconnect() }
                    } catch (e: Exception) {
                        failure = e.message ?: "Could not load ElevenLabs voices."
                        emptyList()
                    }
                    runOnUiThread {
                        text = "FIND BRITISH FEMININE VOICES"
                        isEnabled = true
                        if (failure != null) {
                            show("Voice search failed: $failure")
                        } else if (choices.isEmpty()) {
                            show("No British feminine voices are currently available to this ElevenLabs account. Add a suitable voice to My Voices in ElevenLabs, then search again.")
                        } else {
                            val names = choices.map { it.second }.toTypedArray()
                            AlertDialog.Builder(this@MainActivity)
                                .setTitle("Choose your Friday-inspired voice")
                                .setItems(names) { _, selected ->
                                    vid.setText(choices[selected].first)
                                    voiceStatus.text = "VOICE SYSTEM • ${choices[selected].second} SELECTED — SAVE SETTINGS, THEN TEST ONLINE"
                                }
                                .setNegativeButton("Cancel", null)
                                .show()
                        }
                    }
                }.start()
            }
        }
        box.addView(browseVoices)
        val spotify = CheckBox(this).apply { text = "Use Spotify for music"; isChecked = store.useSpotify }
        val read = CheckBox(this).apply { text = "Read incoming messages aloud"; isChecked = store.readAloud }
        val access = Button(this).apply {
            text = "Grant notification access"
            setOnClickListener { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        fun saveVoiceCredentialsForTest() {
            store.elevenKey = elKey.text.toString().trim()
            store.voiceId = vid.text.toString().trim()
        }
        val testOnlineVoice = Button(this).apply {
            text = "TEST ONLINE • ELEVENLABS"
            setOnClickListener {
                saveVoiceCredentialsForTest()
                voiceStatus.text = "VOICE SYSTEM • TESTING ONLINE ELEVENLABS…"
                Speaker.testOnlineVoice()
            }
        }
        val testOfflineVoice = Button(this).apply {
            text = "TEST OFFLINE • LOCAL FRIDAY"
            setOnClickListener {
                voiceStatus.text = "VOICE SYSTEM • TESTING ON-DEVICE VOICE…"
                Speaker.testOfflineVoice()
            }
        }
        val installOfflineVoice = Button(this).apply {
            text = "INSTALL / MANAGE OFFLINE VOICE"
            setOnClickListener {
                try {
                    startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA))
                } catch (_: Exception) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
        }
        box.addView(spotify)
        box.addView(read)
        box.addView(access)
        box.addView(testOnlineVoice)
        box.addView(testOfflineVoice)
        box.addView(installOfflineVoice)
        AlertDialog.Builder(this)
            .setTitle("J.A.R.V.I.S. SETTINGS")
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton("Save") { _, _ ->
                store.name = name.text.toString().trim()
                store.area = area.text.toString().trim()
                store.apiKey = key.text.toString().trim()
                store.qwenApiKey = qwenKey.text.toString().trim()
                store.qwenModel = qwenModel.text.toString().trim()
                store.qwenBaseUrl = qwenBaseUrl.text.toString().trim()
                store.aiProvider = provider.text.toString().trim().lowercase(Locale.ROOT)
                store.nvidiaApiKey = nvidiaKey.text.toString().trim()
                store.nvidiaModel = nvidiaModel.text.toString().trim()
                store.anthropicModel = anthropicModel.text.toString().trim()
                store.elevenKey = elKey.text.toString().trim()
                store.voiceId = vid.text.toString().trim()
                store.useSpotify = spotify.isChecked
                store.readAloud = read.isChecked
                voiceStatus.text = if (store.elevenKey.isBlank()) "VOICE SYSTEM • AUTO / LOCAL VOICE" else "VOICE SYSTEM • AUTO / ONLINE CONFIGURED"
                show("Settings saved, sir.")
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroy() {
        uiHandler.removeCallbacks(clockTick)
        voice?.stop()
        super.onDestroy()
    }
}
