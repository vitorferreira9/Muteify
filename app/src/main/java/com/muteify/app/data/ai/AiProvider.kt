package com.muteify.app.data.ai

import java.net.URI

/** Where the assistant's model can come from. [local] ones are programs on the user's network. */
enum class AiProvider(
    val id: String,
    val label: String,
    val local: Boolean,
    /** The service's fixed address; empty for local programs, which the user points to. */
    val url: String,
    /** Where a key is made, or the program is downloaded. */
    val helpUrl: String?,
    /** The port a local program listens on. */
    val port: Int? = null,
) {
    GEMINI("gemini", "Google Gemini", false, "https://generativelanguage.googleapis.com/v1beta/openai", "https://aistudio.google.com/apikey"),
    OPENAI("openai", "OpenAI", false, "https://api.openai.com/v1", "https://platform.openai.com/api-keys"),
    ANTHROPIC("anthropic", "Anthropic Claude", false, "https://api.anthropic.com/v1", "https://console.anthropic.com/settings/keys"),
    OPENROUTER("openrouter", "OpenRouter", false, "https://openrouter.ai/api/v1", "https://openrouter.ai/keys"),
    OLLAMA("ollama", "Ollama", true, "", "https://ollama.com", 11434),
    LM_STUDIO("lmstudio", "LM Studio", true, "", "https://lmstudio.ai", 1234),
    CUSTOM("custom", "llama.cpp / other", true, "", null, 8080),
    ;

    companion object {
        fun fromId(id: String?): AiProvider? = entries.firstOrNull { it.id == id }
    }
}

/** One model at one provider, ready to be asked. */
data class Endpoint(val provider: AiProvider, val url: String, val key: String?, val model: String)

/** Hosts that stay inside the user's own network, the only ones asked without encryption. */
private fun isPrivateHost(host: String): Boolean {
    if (host == "localhost" || host.endsWith(".local") || host == "[::1]") return true
    val parts = host.split('.').map { it.toIntOrNull() }
    if (parts.size != 4 || parts.any { it == null || it !in 0..255 }) return false
    val (a, b) = parts.map { it!! }
    // 100.64/10 is the range of private tunnels such as Tailscale.
    return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 100 && b in 64..127)
}

/**
 * The address typed for a local program, completed ("192.168.0.5:11434" gains `http://` and
 * `/v1`), or null when it is not one the app may talk to.
 */
fun localUrl(typed: String): String? {
    val text = typed.trim().trimEnd('/')
    if (text.isEmpty()) return null
    val whole = if ("://" in text) text else "http://$text"
    val uri = runCatching { URI(whole) }.getOrNull() ?: return null
    val host = uri.host ?: return null
    val safe = uri.scheme == "https" || (uri.scheme == "http" && isPrivateHost(host))
    if (!safe) return null
    return if (uri.path.isNullOrEmpty()) "$whole/v1" else whole
}
