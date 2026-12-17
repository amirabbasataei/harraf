package ir.harraf.gateway

import java.io.File

data class Config(
    val host: String,
    val port: Int,
    val provider: String,
    val model: String,
    val avalAiKey: String,
    /** Access code to tester name. */
    val testers: Map<String, String>,
    /** The app stops at 60 seconds; the default leaves room for rounding. */
    val maxClipSeconds: Double,
    val dailySecondsPerUser: Double,
    val usageFile: File,
) {
    companion object {
        /** Throws with a readable message when a setting is missing or wrong. */
        fun from(env: Map<String, String>): Config {
            fun value(name: String, default: String) = env[name]?.takeIf { it.isNotBlank() } ?: default
            fun number(name: String, default: String) = requireNotNull(value(name, default).toDoubleOrNull()) {
                "$name must be a number"
            }

            val provider = value("STT_PROVIDER", "avalai")
            val key = value("AVALAI_API_KEY", "")
            require(provider != "avalai" || key.isNotEmpty()) { "AVALAI_API_KEY is empty" }
            return Config(
                host = value("HOST", "127.0.0.1"),
                port = number("PORT", "8080").toInt(),
                provider = provider,
                model = value("STT_MODEL", "scribe_v2"),
                avalAiKey = key,
                testers = parseTesters(value("ACCESS_TOKENS", "")),
                maxClipSeconds = number("MAX_CLIP_SECONDS", "65"),
                dailySecondsPerUser = number("DAILY_SECONDS_PER_USER", "1800"),
                usageFile = File(value("USAGE_FILE", "data/usage.csv")),
            )
        }

        private fun parseTesters(value: String): Map<String, String> {
            val pairs = value.split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { entry ->
                val name = entry.substringBefore(':').trim()
                val code = entry.substringAfter(':', "").trim()
                require(':' in entry && name.matches(Regex("[A-Za-z0-9_-]+"))) {
                    "ACCESS_TOKENS: every entry must look like name:code, for example ali:0123456789abcdef"
                }
                require(code.length >= 12) { "ACCESS_TOKENS: the code for $name must have at least 12 characters" }
                code to name
            }
            require(pairs.isNotEmpty()) { "ACCESS_TOKENS is empty" }
            require(pairs.distinctBy { it.first }.size == pairs.size) { "ACCESS_TOKENS: two testers share a code" }
            require(pairs.distinctBy { it.second }.size == pairs.size) { "ACCESS_TOKENS: two testers share a name" }
            return pairs.toMap()
        }
    }
}

/** Reads KEY=VALUE lines. Returns nothing when the file does not exist. */
fun readDotEnv(file: File): Map<String, String> {
    if (!file.exists()) return emptyMap()
    return file.readLines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && '=' in it }
        .associate { it.substringBefore('=').trim() to it.substringAfter('=').trim().trim('"', '\'') }
}
