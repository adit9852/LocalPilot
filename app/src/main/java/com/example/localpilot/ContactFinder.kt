package com.example.localpilot

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.Locale

data class Contact(val name: String, val number: String)

/** Reads saved contacts. Needs the READ_CONTACTS permission. */
class ContactFinder(context: Context) {

    private val appContext = context.applicationContext

    /** One entry per name, using the default number if there is one, then the mobile number. */
    fun all(): List<Contact> {
        val best = LinkedHashMap<String, Pair<Int, Contact>>()
        appContext.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(
                Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER,
                Phone.TYPE, Phone.IS_SUPER_PRIMARY
            ),
            null, null, null
        )?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(0) ?: continue
                val number = cursor.getString(2) ?: cursor.getString(1) ?: continue
                val rank = when {
                    cursor.getInt(4) != 0 -> 2
                    cursor.getInt(3) == Phone.TYPE_MOBILE -> 1
                    else -> 0
                }
                val current = best[name]
                if (current == null || rank > current.first) best[name] = rank to Contact(name, number)
            }
        }
        return best.values.map { it.second }
    }

    /** Digits with the country code, which WhatsApp links need, e.g. 919876543210. */
    fun internationalDigits(number: String): String? {
        val phone = appContext.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        val country = listOf(phone?.simCountryIso, phone?.networkCountryIso, Locale.getDefault().country)
            .firstOrNull { !it.isNullOrBlank() }
            ?.uppercase(Locale.ROOT)
            ?: return null
        return PhoneNumberUtils.formatNumberToE164(number, country)?.filter { it.isDigit() }
    }
}

private val phoneNumber = Regex("""\+?\d[\d \-()]{2,}""")

internal fun isPhoneNumber(text: String) = phoneNumber.matches(text)

/** Saved names matching [spoken]. More than one means we should ask which. */
internal fun matchNames(spoken: String, names: List<String>, allowTypos: Boolean = true): List<String> {
    val wanted = words(spoken)
    if (wanted.isEmpty()) return emptyList()

    names.filter { words(it) == wanted }.ifEmpty { null }?.let { return it }
    names.filter { words(it).containsAll(wanted) }.ifEmpty { null }?.let { return it }
    if (!allowTypos) return emptyList()

    // Speech recognition often spells names differently: "Janvi" for "Jaanvi".
    val scored = names.mapNotNull { name -> typoScore(wanted, words(name))?.let { name to it } }
    val lowest = scored.minOfOrNull { it.second } ?: return emptyList()
    return scored.filter { it.second == lowest }.map { it.first }
}

/**
 * Splits "Jaanvi Khetri hi" into the matching names and the message "hi",
 * using the longest start of the text that is a saved name.
 */
internal fun splitNameAndMessage(text: String, names: List<String>): Pair<List<String>, String> {
    val parts = text.split(" ").filter { it.isNotBlank() }
    for (allowTypos in listOf(false, true)) {
        for (count in parts.size downTo 1) {
            val matches = matchNames(parts.take(count).joinToString(" "), names, allowTypos)
            if (matches.isNotEmpty()) return matches to parts.drop(count).joinToString(" ")
        }
    }
    return emptyList<String>() to ""
}

private fun words(text: String): List<String> =
    text.lowercase().split(Regex("""[^\p{L}\p{M}\p{N}]+""")).filter { it.isNotEmpty() }

/** Total letters that differ, or null if any word is too different. */
private fun typoScore(wanted: List<String>, name: List<String>): Int? {
    var total = 0
    for (word in wanted) {
        val distance = name.minOfOrNull { editDistance(word, it) } ?: return null
        if (distance > word.length / 4) return null
        total += distance
    }
    return total
}

private fun editDistance(a: String, b: String): Int {
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val replace = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(replace, previous[j] + 1, current[j - 1] + 1)
        }
        previous = current
    }
    return previous[b.length]
}
