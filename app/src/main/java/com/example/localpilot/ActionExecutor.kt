package com.example.localpilot

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri

/** Runs a [DeviceAction] and returns a short sentence to show and speak. */
class ActionExecutor(context: Context) {

    private val appContext = context.applicationContext

    fun run(action: DeviceAction): String = when (action) {
        is DeviceAction.Torch -> setTorch(action.on)
        is DeviceAction.OpenApp -> openApp(action.name)
        is DeviceAction.YouTubeSearch -> searchYouTube(action.query)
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
