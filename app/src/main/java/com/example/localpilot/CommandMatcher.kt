package com.example.localpilot

/** Something the phone can do. Add a new action here, then handle it in [ActionExecutor]. */
sealed interface DeviceAction {
    data class Torch(val on: Boolean) : DeviceAction
    data class OpenApp(val name: String) : DeviceAction
    data class YouTubeSearch(val query: String) : DeviceAction

    /** [to] is a saved name or a phone number. */
    data class Call(val to: String) : DeviceAction

    /** A null [message] means it may still be at the end of [to], as in "Jaanvi hi". */
    data class WhatsApp(val to: String, val message: String?) : DeviceAction
}

/**
 * Recognises obvious commands without the model, so they run instantly.
 * Returns null for anything else, which then goes to Gemma as a normal message.
 */
object CommandMatcher {

    private const val TORCH = """(?:the |my )?(?:flash ?light|flash|torch ?light|torch)"""
    private const val YOUTUBE = """(?:the )?(?:youtube|you tube|yt)(?: app)?"""
    private const val FIND = """(?:search|look up|look|find|play|watch)(?: for)?"""

    private const val WHATSAPP = """(?:the )?whats ?app"""
    private const val THEN = """,? (?:and then|and|then|to)"""
    private const val OPEN_WHATSAPP = """(?:open|launch|start|go to) $WHATSAPP(?:$THEN)?"""
    private const val MESSAGE = """(?:message|text|send (?:a )?message to)"""

    private val politeStart =
        regex("""^(?:(?:hey|ok|okay|please|(?:local ?)?pilot|can you|could you|will you|would you),? )+""")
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

    /** Which group holds the person and which holds the message. 0 means no message group. */
    private class MessagePattern(val regex: Regex, val to: Int, val message: Int)

    private val whatsAppPatterns = listOf(
        // "open WhatsApp and search for Jaanvi and message her hi"
        MessagePattern(
            regex(
                """$OPEN_WHATSAPP (?:search|look|find)(?: for)? (.+?)$THEN """ +
                    """(?:$MESSAGE|send|tell|write|say)(?: (?:her|him|them))?(?: (?:a )?message)?""" +
                    """(?: saying| that)? (.+)"""
            ), to = 1, message = 2
        ),
        // "open WhatsApp and search for Jaanvi"
        MessagePattern(regex("""$OPEN_WHATSAPP (?:search|look|find)(?: for)? (.+)"""), 1, 0),
        // "open WhatsApp and message Jaanvi saying hi"
        MessagePattern(regex("""$OPEN_WHATSAPP $MESSAGE (.+?) saying (.+)"""), 1, 2),
        // "open WhatsApp and message Jaanvi hi"
        MessagePattern(regex("""$OPEN_WHATSAPP $MESSAGE (.+)"""), 1, 0),
        // "open WhatsApp and send hi to Jaanvi"
        MessagePattern(regex("""$OPEN_WHATSAPP send (.+) to (.+)"""), 2, 1),
        // "message Jaanvi on WhatsApp saying hi"
        MessagePattern(regex("""$MESSAGE (.+?) (?:on|in|via) $WHATSAPP(?: saying| that)? (.+)"""), 1, 2),
        // "message Jaanvi hi on WhatsApp"
        MessagePattern(regex("""$MESSAGE (.+) (?:on|in|via) $WHATSAPP"""), 1, 0),
        // "send hi to Jaanvi on WhatsApp"
        MessagePattern(regex("""send (.+) to (.+) (?:on|in|via) $WHATSAPP"""), 2, 1),
        // "send hi on WhatsApp to Jaanvi"
        MessagePattern(regex("""send (.+) (?:on|in|via) $WHATSAPP to (.+)"""), 2, 1),
        // "WhatsApp Jaanvi saying hi", "send a WhatsApp message to Jaanvi saying hi"
        MessagePattern(regex("""(?:send (?:a )?)?whats ?app(?: message)?(?: to)? (.+?) saying (.+)"""), 1, 2),
        MessagePattern(regex("""send (?:a )?whats ?app(?: message)? to (.+)"""), 1, 0),
        // "message Jaanvi saying hi"
        MessagePattern(regex("""$MESSAGE (.+?) saying (.+)"""), 1, 2)
    )

    private val callPatterns = listOf(
        regex("""(?:call|dial)(?: up)? (.+)"""),
        regex("""(?:make|place) (?:a )?(?:phone )?call to (.+)"""),
        // "Ayush ko call karo"
        regex("""(.+) ko call""")
    )

    // "call me Sam", "call of duty", "call Riya on WhatsApp"
    private val notAPerson =
        regex("""(?:me|of|an?|the|it|this|that)(?: .*)?|.* (?:and|then|on|in|for) .*""")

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
        whatsAppPatterns.forEach { pattern ->
            val groups = pattern.regex.matchEntire(command)?.groupValues ?: return@forEach
            val message = if (pattern.message == 0) null else groups[pattern.message].trim()
            return DeviceAction.WhatsApp(to = groups[pattern.to].trim(), message = message)
        }
        callPatterns.firstValue(command)?.let { name ->
            val looksLikePerson = isPhoneNumber(name) ||
                (name.split(" ").size <= 4 && !notAPerson.matches(name))
            if (looksLikePerson) return DeviceAction.Call(name)
        }
        listOf(openPattern).firstValue(command)?.let { name ->
            val looksLikeApp = name.split(" ").size <= 3 && !notAnAppName.matches(name)
            if (looksLikeApp) return DeviceAction.OpenApp(name)
        }
        return null
    }

    /** Reads the answer to "Call Ayush?". Null means it was neither yes nor no. */
    fun yesOrNo(text: String): Boolean? = when (text.trim().trimEnd('.', '!').lowercase()) {
        "yes", "yeah", "yep", "ok", "okay", "sure", "call", "yes call", "haan", "haan ji" -> true
        "no", "nope", "cancel", "stop", "don't", "nahi", "nahin" -> false
        else -> null
    }

    private fun List<Regex>.firstValue(command: String): String? =
        firstNotNullOfOrNull { it.matchEntire(command)?.groupValues?.get(1)?.trim() }

    private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)
}
