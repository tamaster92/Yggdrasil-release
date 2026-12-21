package dev.yggdrasil.core.data.emulator

/**
 * Reads the small YAML subset that emulator profiles use: `key: value`, inline lists `[a, b]`, and one level of nesting
 * (a `key:` line followed by indented `key: value` pairs). Comments start with `#`. Values are strings or string lists.
 */
object MiniYaml {
    fun parse(text: String): Map<String, Any> {
        val root = linkedMapOf<String, Any>()
        var section: MutableMap<String, Any>? = null
        for (raw in text.lines()) {
            val line = raw.substringBefore(" #").trimEnd()
            if (line.isBlank() || line.trimStart().startsWith("#")) continue
            val indented = line.first().isWhitespace()
            val body = line.trim()
            val colon = body.indexOf(':')
            require(colon > 0) { "Not a key: $body" }
            val key = body.substring(0, colon).trim()
            val value = body.substring(colon + 1).trim()
            if (!indented) {
                if (value.isEmpty()) {
                    section = linkedMapOf()
                    root[key] = section
                } else {
                    section = null
                    root[key] = scalar(value)
                }
            } else {
                requireNotNull(section) { "Indented line with no section: $body" }[key] = scalar(value)
            }
        }
        return root
    }

    private fun scalar(value: String): Any =
        if (value.startsWith("[") && value.endsWith("]")) {
            value.removeSurrounding("[", "]").split(',').map { unquote(it.trim()) }.filter { it.isNotEmpty() }
        } else {
            unquote(value)
        }

    private fun unquote(value: String) = value.removeSurrounding("\"").removeSurrounding("'")
}
