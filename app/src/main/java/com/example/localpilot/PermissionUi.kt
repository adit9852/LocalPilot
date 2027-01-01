package com.example.localpilot

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

/**
 * Returns a function that asks Android for a permission. If Android no longer shows its popup
 * because the user said no before, it opens the app's Settings page instead.
 */
@Composable
fun rememberPermissionRequester(
    onResult: (AppPermission, Boolean) -> Unit
): (AppPermission) -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val currentOnResult by rememberUpdatedState(onResult)
    var asking by rememberSaveable { mutableStateOf<AppPermission?>(null) }

    fun finish() {
        val permission = asking ?: return
        asking = null
        val granted = permission.isGranted(context)
        if (!granted) markRefused(context, permission)
        currentOnResult(permission, granted)
    }

    val popup = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { finish() }
    val settings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { finish() }

    return { permission ->
        asking = permission
        val systemName = permission.systemName
        when {
            permission.isGranted(context) -> finish()
            systemName == null -> settings.launch(
                settingsPage(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            )
            activity != null && popupIsBlocked(activity, permission, systemName) -> settings.launch(
                settingsPage(context, Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            )
            else -> popup.launch(systemName)
        }
    }
}

private fun settingsPage(context: Context, action: String) =
    Intent(action, Uri.fromParts("package", context.packageName, null))

private fun refusals(context: Context) = context.getSharedPreferences("permissions", Context.MODE_PRIVATE)

private fun markRefused(context: Context, permission: AppPermission) {
    refusals(context).edit().putBoolean(permission.name, true).apply()
}

private fun popupIsBlocked(activity: Activity, permission: AppPermission, systemName: String) =
    refusals(activity).getBoolean(permission.name, false) &&
        !ActivityCompat.shouldShowRequestPermissionRationale(activity, systemName)

/** Our own popup, shown before Android's, explaining why. */
@Composable
fun PermissionPopup(permission: AppPermission, onAllow: () -> Unit, onDismiss: () -> Unit) {
    Popup(
        icon = Icons.of(permission),
        title = "Allow ${permission.title.lowercase()}?",
        text = permission.reason,
        confirm = "Continue",
        dismiss = "Not now",
        onConfirm = onAllow,
        onDismiss = onDismiss
    )
}

@Composable
fun CallPopup(contact: Contact, onCall: () -> Unit, onDismiss: () -> Unit) {
    val hasPhoneAccess = AppPermission.PHONE.isGranted(LocalContext.current)
    Popup(
        icon = Icons.Phone,
        title = "Call ${contact.name}?",
        text = when {
            !hasPhoneAccess -> "Android will ask once to let LocalPilot make calls."
            contact.number != contact.name -> contact.number
            else -> null
        },
        confirm = "Call",
        dismiss = "Cancel",
        onConfirm = onCall,
        onDismiss = onDismiss
    )
}

@Composable
private fun Popup(
    icon: ImageVector,
    title: String,
    text: String?,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surface) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().padding(24.dp)
            ) {
                IconCircle(icon, size = 56)
                Text(
                    text = title,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp)
                )
                if (text != null) {
                    Text(
                        text = text,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                Button(
                    onClick = onConfirm,
                    modifier = Modifier.padding(top = 20.dp).fillMaxWidth()
                ) {
                    Text(confirm, modifier = Modifier.padding(vertical = 4.dp))
                }
                TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text(dismiss) }
            }
        }
    }
}

@Composable
internal fun IconCircle(icon: ImageVector, size: Int = 40) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size.dp)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size((size / 2).dp)
        )
    }
}

/** The hands-free switch and every permission in one place. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val handsFree by HandsFree.enabled.collectAsState()
    var turningOn by rememberSaveable { mutableStateOf(false) }

    // Permissions can change in Settings, so check them again whenever we come back.
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh++ }

    fun nextForHandsFree() = listOf(AppPermission.MICROPHONE, AppPermission.OVERLAY)
        .firstOrNull { !it.isGranted(context) }

    fun enableHandsFree() {
        turningOn = false
        HandsFree.setEnabled(context, true)
        HandsFree.sync(context)
    }

    // Turning on hands-free may need two permissions, asked one after the other.
    var requestNext: (AppPermission) -> Unit = {}
    val request = rememberPermissionRequester { _, granted ->
        refresh++
        if (turningOn) {
            val next = nextForHandsFree()
            when {
                !granted -> turningOn = false
                next != null -> requestNext(next)
                else -> enableHandsFree()
            }
        }
    }
    requestNext = request

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
        ) {
            Text("Set up LocalPilot", fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)

            SheetRow(
                icon = Icons.Layers,
                title = "Listen over other apps",
                text = "Shows a small bubble that waits for commands. Tap it to pause, hold it to turn off.",
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Switch(
                    checked = handsFree,
                    onCheckedChange = { on ->
                        if (on) {
                            val next = nextForHandsFree()
                            if (next == null) {
                                enableHandsFree()
                            } else {
                                turningOn = true
                                request(next)
                            }
                        } else {
                            HandsFree.setEnabled(context, false)
                            HandsFree.sync(context)
                        }
                    }
                )
            }

            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
            Text(
                text = "Permissions",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
            key(refresh) {
                AppPermission.entries.forEach { permission ->
                    SheetRow(Icons.of(permission), permission.title, permission.reason) {
                        if (permission.isGranted(context)) {
                            Icon(
                                imageVector = Icons.Check,
                                contentDescription = "Allowed",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(12.dp).size(24.dp)
                            )
                        } else {
                            TextButton(onClick = { request(permission) }) { Text("Allow") }
                        }
                    }
                }
            }

            Button(onClick = onDismiss, modifier = Modifier.padding(top = 16.dp).fillMaxWidth()) {
                Text("Done", modifier = Modifier.padding(vertical = 4.dp))
            }
        }
    }
}

@Composable
private fun SheetRow(
    icon: ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: @Composable () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth().padding(vertical = 10.dp)
    ) {
        IconCircle(icon)
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium)
            Text(
                text = text,
                fontSize = 14.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        action()
    }
}
