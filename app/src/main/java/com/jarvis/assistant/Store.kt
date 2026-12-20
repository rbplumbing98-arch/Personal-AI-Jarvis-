package com.jarvis.assistant

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Small on-device store. The API key is encrypted with an Android Keystore AES key.
 * Other non-secret preferences remain in private app SharedPreferences.
 */
class Store(context: Context) {
    private val app = context.applicationContext
    private val sp = app.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    private val secretPrefs = app.getSharedPreferences("jarvis_secure", Context.MODE_PRIVATE)

    /** Selectable response personality; separate from voice and AI provider settings. */
    var personality: String
        get() = if (sp.getString("personality", "jarvis") == "ultron") "ultron" else "jarvis"
        set(v) { sp.edit().putString("personality", if (v.equals("ultron", true)) "ultron" else "jarvis").apply() }

    var name: String
        get() = sp.getString("name", "") ?: ""
        set(v) { sp.edit().putString("name", v).apply() }
    var area: String
        get() = sp.getString("area", "") ?: ""
        set(v) { sp.edit().putString("area", v).apply() }

    var apiKey: String
        get() {
            val encrypted = secretPrefs.getString("api_key", null)
            if (!encrypted.isNullOrBlank()) return decrypt(encrypted).orEmpty()
            // One-time migration from the previous plaintext preference.
            val legacy = sp.getString("apikey", null)
            if (!legacy.isNullOrBlank()) {
                setEncryptedApiKey(legacy)
                sp.edit().remove("apikey").apply()
                return legacy
            }
            return ""
        }
        set(v) {
            if (v.isBlank()) secretPrefs.edit().remove("api_key").apply()
            else setEncryptedApiKey(v)
            sp.edit().remove("apikey").apply()
        }

    private fun setEncryptedApiKey(value: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            secretPrefs.edit().putString("api_key", packed).apply()
        } catch (e: Exception) {
            // Do not fall back to storing a secret in plaintext.
            secretPrefs.edit().remove("api_key").apply()
        }
    }

    private fun decrypt(packed: String): String? {
        return try {
            val parts = packed.split(":", limit = 2)
            if (parts.size != 2) null else {
                val iv = Base64.decode(parts[0], Base64.NO_WRAP)
                val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
                String(cipher.doFinal(ciphertext), Charsets.UTF_8)
            }
        } catch (e: Exception) { null }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            ).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    var elevenKey: String
        get() = secretPrefs.getString("el_key", null)?.let { decrypt(it) }.orEmpty()
        set(v) {
            if (v.isBlank()) secretPrefs.edit().remove("el_key").apply() else putEncrypted("el_key", v)
        }
    var nvidiaApiKey: String
        get() = secretPrefs.getString("nvidia_key", null)?.let { decrypt(it) }.orEmpty()
        set(v) {
            if (v.isBlank()) secretPrefs.edit().remove("nvidia_key").apply() else putEncrypted("nvidia_key", v)
        }

    /** QwenCloud key is encrypted with Android Keystore AES-GCM. */
    var qwenApiKey: String
        get() = secretPrefs.getString("qwen_key", null)?.let { decrypt(it) }.orEmpty()
        set(v) {
            if (v.isBlank()) secretPrefs.edit().remove("qwen_key").apply() else putEncrypted("qwen_key", v)
        }

    var qwenBaseUrl: String
        get() = sp.getString("qwen_base_url", "https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1") ?: "https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1"
        set(v) {
            val clean = v.trim().trimEnd('/')
            sp.edit().putString("qwen_base_url", clean.ifBlank { "https://ap-southeast-1.maas.qwencloudapi.com/compatible-mode/v1" }).apply()
        }

    var qwenModel: String
        get() = sp.getString("qwen_model", "qwen3.7-plus") ?: "qwen3.7-plus"
        set(v) { sp.edit().putString("qwen_model", v.trim().ifBlank { "qwen3.7-plus" }).apply() }

    var aiProvider: String
        get() {
            // Preserve an existing explicit choice; new installs use Qwen online + local Qwen fallback.
            if (!sp.getBoolean("qwen_hybrid_default_migrated", false)) {
                val previous = sp.getString("ai_provider", null)
                if (previous == "nvidia" || previous == "anthropic") sp.edit().putString("online_provider", previous).apply()
                // Older app versions auto-selected local mode by default. Move that legacy default
                // to the newly requested hybrid mode while keeping explicit cloud selections.
                val wasLegacyLocalDefault = previous == "local" && sp.getBoolean("local_ai_default_migrated", false)
                val migrated = if (previous == null || wasLegacyLocalDefault) "hybrid" else previous
                sp.edit().putString("ai_provider", migrated)
                    .putBoolean("qwen_hybrid_default_migrated", true).apply()
            }
            return when (sp.getString("ai_provider", "hybrid")) {
                "local" -> "local"
                "nvidia" -> "nvidia"
                "anthropic" -> "anthropic"
                "qwen" -> "qwen"
                else -> "hybrid"
            }
        }
        set(v) {
            val provider = when (v.trim().lowercase()) {
                "local" -> "local"
                "nvidia" -> "nvidia"
                "anthropic" -> "anthropic"
                "qwen" -> "qwen"
                else -> "hybrid"
            }
            sp.edit().putString("ai_provider", provider).apply()
            if (provider != "local" && provider != "hybrid") sp.edit().putString("online_provider", provider).apply()
        }

    var onlineProvider: String
        get() = when (sp.getString("online_provider", "qwen")) {
            "anthropic" -> "anthropic"
            "nvidia" -> "nvidia"
            else -> "qwen"
        }
        set(v) { sp.edit().putString("online_provider", if (v == "anthropic" || v == "nvidia") v else "qwen").apply() }

    var nvidiaModel: String
        get() = sp.getString("nvidia_model", "meta/llama-3.3-70b-instruct") ?: "meta/llama-3.3-70b-instruct"
        set(v) { sp.edit().putString("nvidia_model", v.trim().ifBlank { "meta/llama-3.3-70b-instruct" }).apply() }

    var anthropicModel: String
        get() = sp.getString("anthropic_model", "claude-sonnet-4-5") ?: "claude-sonnet-4-5"
        set(v) { sp.edit().putString("anthropic_model", v.trim().ifBlank { "claude-sonnet-4-5" }).apply() }

    var voiceId: String
        get() = sp.getString("voice_id", DEFAULT_VOICE)?.ifBlank { DEFAULT_VOICE } ?: DEFAULT_VOICE
        set(v) { sp.edit().putString("voice_id", v.ifBlank { DEFAULT_VOICE }).apply() }

    private fun putEncrypted(prefKey: String, value: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val packed = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            secretPrefs.edit().putString(prefKey, packed).apply()
        } catch (e: Exception) {
            secretPrefs.edit().remove(prefKey).apply()
        }
    }

    var useSpotify: Boolean
        get() = sp.getBoolean("spotify", true)
        set(v) { sp.edit().putBoolean("spotify", v).apply() }
    var readAloud: Boolean
        get() = sp.getBoolean("read", false)
        set(v) { sp.edit().putBoolean("read", v).apply() }

    private fun arr(k: String): JSONArray = try { JSONArray(sp.getString(k, "[]")) } catch (e: Exception) { JSONArray() }
    private fun obj(k: String): JSONObject = try { JSONObject(sp.getString(k, "{}")) } catch (e: Exception) { JSONObject() }
    private fun list(k: String): List<String> { val a = arr(k); return (0 until a.length()).map { a.getString(it) } }
    private fun add(k: String, v: String) {
        val a = arr(k)
        a.put(v)
        // Bound local storage so repeated voice notes cannot grow forever.
        while (a.length() > 200) a.remove(0)
        sp.edit().putString(k, a.toString()).apply()
    }

    data class MemoryEntry(val id: String, val category: String, val text: String, val updatedAt: Long)

    fun memories(): List<MemoryEntry> {
        val a = arr("memory_entries")
        val saved = (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val value = o.optString("text").trim()
            if (value.isBlank()) null else MemoryEntry(o.optString("id", "memory-$i"), o.optString("category", "Personal"), value, o.optLong("updatedAt", 0L))
        }
        val known = saved.map { it.text }.toSet()
        val legacyNotes = notes().filter { it !in known }.mapIndexed { i, value -> MemoryEntry("legacy-note-$i", "Notes", value, 0L) }
        val legacyFacts = facts().filter { it !in known }.mapIndexed { i, value -> MemoryEntry("legacy-fact-$i", "Personal", value, 0L) }
        return (saved + legacyNotes + legacyFacts).sortedByDescending { it.updatedAt }
    }

    fun saveMemory(id: String?, category: String, text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val effectiveId = if (id?.startsWith("legacy-") == true) null else id
        if (id?.startsWith("legacy-") == true) deleteMemory(id)
        val a = arr("memory_entries")
        val next = JSONArray()
        var replaced = false
        for (i in 0 until a.length()) {
            val item = a.optJSONObject(i) ?: continue
            if (effectiveId != null && item.optString("id") == effectiveId) {
                next.put(JSONObject().put("id", effectiveId).put("category", category).put("text", clean).put("updatedAt", System.currentTimeMillis()))
                replaced = true
            } else next.put(item)
        }
        if (!replaced) next.put(JSONObject().put("id", "mem-${System.currentTimeMillis()}").put("category", category).put("text", clean).put("updatedAt", System.currentTimeMillis()))
        while (next.length() > 300) next.remove(0)
        sp.edit().putString("memory_entries", next.toString()).apply()
    }

    fun deleteMemory(id: String) {
        if (id.startsWith("legacy-note-")) {
            val index = id.substringAfterLast("-").toIntOrNull() ?: return
            val values = notes().toMutableList()
            if (index in values.indices) values.removeAt(index)
            sp.edit().putString("notes", JSONArray(values).toString()).apply()
            return
        }
        if (id.startsWith("legacy-fact-")) {
            val index = id.substringAfterLast("-").toIntOrNull() ?: return
            val values = facts().toMutableList()
            if (index in values.indices) values.removeAt(index)
            sp.edit().putString("facts", JSONArray(values).toString()).apply()
            return
        }
        val a = arr("memory_entries")
        val next = JSONArray()
        var removedText: String? = null
        for (i in 0 until a.length()) {
            val item = a.optJSONObject(i) ?: continue
            if (item.optString("id") == id) removedText = item.optString("text")
            else next.put(item)
        }
        sp.edit().putString("memory_entries", next.toString()).apply()

        // Older versions mirrored manager entries into notes; remove that mirror too.
        if (!removedText.isNullOrBlank()) {
            val currentNotes = notes()
            val remainingNotes = currentNotes.filterNot { it == removedText }
            if (remainingNotes.size != currentNotes.size) {
                sp.edit().putString("notes", JSONArray(remainingNotes).toString()).apply()
            }
        }
    }

    /** Small rolling conversation window for contextual follow-up questions. */
    data class ChatTurn(val role: String, val text: String)

    fun conversation(): List<ChatTurn> {
        val a = arr("conversation")
        return (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val role = o.optString("role")
            val text = o.optString("text").trim()
            if ((role != "user" && role != "assistant") || text.isBlank()) null else ChatTurn(role, text)
        }
    }

    fun rememberTurn(role: String, text: String) {
        if (role != "user" && role != "assistant") return
        val clean = text.trim().take(1800)
        if (clean.isBlank()) return
        val a = arr("conversation")
        a.put(JSONObject().put("role", role).put("text", clean).put("at", System.currentTimeMillis()))
        while (a.length() > 12) a.remove(0)
        sp.edit().putString("conversation", a.toString()).apply()
    }

    fun clearConversation() { sp.edit().remove("conversation").remove("cache").apply() }

    fun notes(): List<String> = list("notes")
    fun addNote(t: String) = add("notes", t)
    fun clearNotes() { sp.edit().remove("notes").apply() }
    fun facts(): List<String> = list("facts")
    fun addFact(t: String) = add("facts", t)
    fun skill(k: String): String? = obj("skills").optString(k, "").ifEmpty { null }
    fun setSkill(k: String, v: String) {
        val o = obj("skills")
        o.put(k, v)
        sp.edit().putString("skills", o.toString()).apply()
    }
    fun skillCount(): Int = obj("skills").length()
    fun bump(k: String) {
        val o = obj("stats")
        o.put(k, o.optInt(k, 0) + 1)
        sp.edit().putString("stats", o.toString()).apply()
    }
    fun topPlay(): String? {
        val o = obj("stats")
        var best: String? = null
        var n = 0
        for (k in o.keys()) {
            if (k.startsWith("play:") && o.getInt(k) > n) { best = k.substring(5); n = o.getInt(k) }
        }
        return best
    }
    fun cached(k: String): String? = obj("cache").optString(k, "").ifEmpty { null }
    fun cachePut(k: String, v: String) {
        val o = obj("cache")
        o.put(k, v)
        while (o.length() > 60) o.remove(o.keys().next())
        sp.edit().putString("cache", o.toString()).apply()
    }
    fun wipeLearned() {
        sp.edit().remove("facts").remove("skills").remove("stats").remove("cache").apply()
    }

    companion object {
        private const val KEY_ALIAS = "jarvis_api_key_aes_gcm"
        const val DEFAULT_VOICE = "gHuiaE9IqRmy6mCWKwS0"
    }
}
