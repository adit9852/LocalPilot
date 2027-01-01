package com.example.localpilot

/** Something the phone can do. Add a new action here, then handle it in [ActionExecutor]. */
sealed interface DeviceAction {
    data class Torch(val on: Boolean) : DeviceAction
    data class OpenApp(val name: String) : DeviceAction
    data class YouTubeSearch(val query: String) : DeviceAction
}

/**
 * Recognises obvious commands without the model, so they run instantly.
 * Returns null for anything else, which then goes to Gemma as a normal message.
 */
object CommandMatcher {

    private const val TORCH = """(?:the |my )?(?:flash ?light|flash|torch ?light|torch)"""
    private const val YOUTUBE = """(?:the )?(?:youtube|you tube|yt)(?: app)?"""
    private const val FIND = """(?:search|look up|look|find|play|watch)(?: for)?"""

    private val politeStart =
        regex("""^(?:(?:hey|ok|okay|please|can you|could you|will you|would you),? )+""")
    private val politeEnd =
        regex("""(?:,? (?:please|for me|now|karo|kardo|kar do))+$""")

    private val torchPatterns = listOf(
        regex("""(?:turn|switch|put) (on|off) $TORCH"""),
        regex("""(?:turn |switch |put )?$TORCH (on|off)"""),
        regex("""(enable|disable|start|stop) $TORCH""")
    )

    private val youTubePatterns = listOf(
        // "open yt and search lo-fi"
        regex("""(?:open|launch|start|go to) $YOUTUBE(?:,? (?:and then|and|then|to))? $FIND (.+)"""),
        // "search youtube for lo-fi", "search on yt lo-fi"
        regex("""(?:search|look|find) (?:on |in )?$YOUTUBE(?: for)? (.+)"""),
        // "play lo-fi on youtube"
        regex("""$FIND (.+?) (?:on|in) $YOUTUBE"""),
        // "youtube search lo-fi"
        regex("""$YOUTUBE search(?: for)? (.+)""")
    )

    private val openPattern =
        regex("""(?:open|launch)(?: up)? (?:the |my )?(.+?)(?: app| application)?""")

    // "open a bank account" or "open WhatsApp and message mum" isn't just an app name.
    private val notAnAppName = regex("""(?:an?|this|that|it)(?: .*)?|.* (?:and|then|to) .*""")

    fun match(text: String): DeviceAction? {
        val command = text.trim()
            .replace(Regex("""\s+"""), " ")
            .trimEnd('.', '!', '?', ' ')
            .replace(politeStart, "")
            .replace(politeEnd, "")

        torchPatterns.firstValue(command)?.let { word ->
            return DeviceAction.Torch(on = word.lowercase() in setOf("on", "enable", "start"))
        }
        youTubePatterns.firstValue(command)?.let { query ->
            return DeviceAction.YouTubeSearch(query)
        }
        listOf(openPattern).firstValue(command)?.let { name ->
            val looksLikeApp = name.split(" ").size <= 3 && !notAnAppName.matches(name)
            if (looksLikeApp) return DeviceAction.OpenApp(name)
        }
        return null
    }

    private fun List<Regex>.firstValue(command: String): String? =
        firstNotNullOfOrNull { it.matchEntire(command)?.groupValues?.get(1)?.trim() }

    private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
