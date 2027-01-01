package com.example.localpilot

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri

sealed interface ActionResult {
    /** Finished, with a short sentence to show and speak. */
    data class Done(val text: String) : ActionResult

    /** Ask the user, then use [ActionExecutor.placeCall]. */
    data class ConfirmCall(val contact: Contact) : ActionResult
}

/** Runs a [DeviceAction]. */
class ActionExecutor(context: Context) {

    private val appContext = context.applicationContext
    private val contacts = ContactFinder(appContext)

    /** What has to be allowed before [action] can run, or null. */
    fun missingPermission(action: DeviceAction): AppPermission? {
        val person = when (action) {
            is DeviceAction.Call -> action.to
            is DeviceAction.WhatsApp -> action.to
            else -> return null
        }
        val needsContacts = !isPhoneNumber(person) && !AppPermission.CONTACTS.isGranted(appContext)
        return if (needsContacts) AppPermission.CONTACTS else null
    }

    fun run(action: DeviceAction): ActionResult = when (action) {
        is DeviceAction.Torch -> ActionResult.Done(setTorch(action.on))
        is DeviceAction.OpenApp -> ActionResult.Done(openApp(action.name))
        is DeviceAction.YouTubeSearch -> ActionResult.Done(searchYouTube(action.query))
        is DeviceAction.Call -> findPersonToCall(action.to)
        is DeviceAction.WhatsApp -> ActionResult.Done(whatsApp(action.to, action.message))
    }

    // setTorchMode doesn't need the CAMERA permission.
    private fun setTorch(on: Boolean): String {
        val cameras = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        return try {
            val cameraId = cameras.cameraIdList.firstOrNull { id ->
                cameras.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "This phone doesn't have a flashlight."

            cameras.setTorchMode(cameraId, on)
            if (on) "Flashlight is on." else "Flashlight is off."
        } catch (e: CameraAccessException) {
            "I couldn't use the flashlight. Another app may be using the camera."
        } catch (e: IllegalArgumentException) {
            "I couldn't use the flashlight on this phone."
        }
    }

    private fun openApp(name: String): String {
        val packages = appContext.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packages.queryIntentActivities(launcherIntent, 0)
            .map { it.loadLabel(packages).toString() to it.activityInfo.packageName }

        val label = bestAppLabel(name, apps.map { it.first })
        val packageName = apps.firstOrNull { it.first == label }?.second
        val intent = packageName?.let { packages.getLaunchIntentForPackage(it) }

        return if (intent != null && start(intent)) {
            "Opening $label."
        } else {
            "I couldn't find an app called $name."
        }
    }

    private fun searchYouTube(query: String): String {
        val inApp = Intent(Intent.ACTION_SEARCH)
            .setPackage("com.google.android.youtube")
            .putExtra("query", query)
        val inBrowser = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(query))
        )

        return if (start(inApp) || start(inBrowser)) {
            "Searching YouTube for $query."
        } else {
            "I couldn't open YouTube."
        }
    }

    // Never calls straight away, because a name can be misheard.
    private fun findPersonToCall(to: String): ActionResult {
        if (isPhoneNumber(to)) return ActionResult.ConfirmCall(Contact(to, to))

        val all = contacts.all()
        val names = matchNames(to, all.map { it.name })
        if (names.size != 1) return ActionResult.Done(whichContact(to, names))
        return ActionResult.ConfirmCall(all.first { it.name == names.single() })
    }

    /** Call this only after the user confirms. Without phone access it opens the dialer instead. */
    fun placeCall(contact: Contact): String {
        val number = Uri.fromParts("tel", contact.number, null)
        return when {
            AppPermission.PHONE.isGranted(appContext) && start(Intent(Intent.ACTION_CALL, number)) ->
                "Calling ${contact.name}."
            start(Intent(Intent.ACTION_DIAL, number)) ->
                "Tap the call button to ring ${contact.name}."
            else -> "I couldn't open the phone app."
        }
    }

    // WhatsApp only lets other apps fill in the message. You press send.
    private fun whatsApp(to: String, message: String?): String {
        val contact: Contact
        val text: String
        if (isPhoneNumber(to)) {
            contact = Contact(to, to)
            text = message.orEmpty()
        } else {
            val all = contacts.all()
            val savedNames = all.map { it.name }
            val (names, rest) =
                if (message == null) splitNameAndMessage(to, savedNames)
                else matchNames(to, savedNames) to message
            if (names.size != 1) return whichContact(to, names)
            contact = all.first { it.name == names.single() }
            text = rest
        }

        val digits = contacts.internationalDigits(contact.number)
            ?: return "The number for ${contact.name} doesn't look right for WhatsApp."
        val link = Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))
        val opened = listOf("com.whatsapp", "com.whatsapp.w4b").any { app ->
            start(Intent(Intent.ACTION_VIEW, link).setPackage(app))
        }

        return when {
            !opened -> "WhatsApp isn't installed on this phone."
            text.isBlank() -> "Opening your chat with ${contact.name}."
            else -> "Your message to ${contact.name} is ready. Tap send in WhatsApp."
        }
    }

    private fun whichContact(spoken: String, matches: List<String>): String =
        if (matches.isEmpty()) {
            "I couldn't find $spoken in your contacts."
        } else {
            "I found ${matches.take(4).joinToString(", ")}. Say the full name of the one you want."
        }

    private fun start(intent: Intent): Boolean = try {
        appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    }
}

private val appNicknames = mapOf(
    "yt" to "youtube",
    "insta" to "instagram",
    "fb" to "facebook"
)

/** Picks the installed app whose label is closest to what was said, or null. */
internal fun bestAppLabel(spoken: String, labels: List<String>): String? {
    fun simplify(text: String) = text.lowercase().filter { it.isLetterOrDigit() }

    val wanted = simplify(spoken).let { appNicknames[it] ?: it }
    if (wanted.isEmpty()) return null

    val shortestFirst = labels.filter { simplify(it).isNotEmpty() }.sortedBy { it.length }
    return shortestFirst.firstOrNull { simplify(it) == wanted }
        ?: shortestFirst.firstOrNull { simplify(it).startsWith(wanted) }
        // "google maps" -> "Maps"
        ?: shortestFirst.firstOrNull { simplify(it).length >= 3 && wanted.endsWith(simplify(it)) }
        ?: shortestFirst.firstOrNull { wanted.length >= 3 && simplify(it).contains(wanted) }
}
