package com.example.localpilot

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Defined here so the project doesn't need the material-icons dependency. */
object Icons {
    val ArrowUp = icon("M4,12l1.41,1.41L11,7.83V20h2V7.83l5.58,5.59L20,12l-8,-8L4,12z")
    val Mic = icon(
        "M12,14c1.66,0 2.99,-1.34 2.99,-3L15,5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
            "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28" +
            "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
    )
    val Stop = icon("M7,7h10v10H7z")
    val Check = icon("M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Tune = icon(
        "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7z" +
            "M21,13v-2H11v2h10zM15,9h2V7h4V5h-4V3h-2v6z"
    )
    val Flashlight = icon(
        "M6,2h12v3H6zM6,7v1l2,3v11h8V11l2,-3V7zM12,15.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5" +
            " 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z"
    )
    val Phone = icon(
        "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24 1.12,0.37" +
            " 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1 -9.39,0 -17,-7.61 -17,-17" +
            " 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74" +
            " -0.25,1.02l-2.2,2.2z"
    )
    val Chat = icon(
        "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z"
    )
    val Play = icon("M8,5v14l11,-7z")
    val Apps = icon(
        "M4,8h4V4H4zM10,20h4v-4h-4zM4,20h4v-4H4zM4,14h4v-4H4zM10,14h4v-4h-4zM16,4v4h4V4z" +
            "M10,8h4V4h-4zM16,14h4v-4h-4zM16,20h4v-4h-4z"
    )
    val Person = icon(
        "M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4 -4,-4 -4,1.79 -4,4 1.79,4 4,4z" +
            "M12,14c-2.67,0 -8,1.34 -8,4v2h16v-2c0,-2.66 -5.33,-4 -8,-4z"
    )
    val Layers = icon(
        "M11.99,18.54l-7.37,-5.73L3,14.07l9,7 9,-7 -1.63,-1.27 -7.38,5.74z" +
            "M12,16l7.36,-5.73L21,9l-9,-7 -9,7 1.63,1.27L12,16z"
    )

    fun of(action: DeviceAction): ImageVector = when (action) {
        is DeviceAction.Torch -> Flashlight
        is DeviceAction.OpenApp -> Apps
        is DeviceAction.YouTubeSearch -> Play
        is DeviceAction.Call -> Phone
        is DeviceAction.WhatsApp -> Chat
    }

    fun of(permission: AppPermission): ImageVector = when (permission) {
        AppPermission.MICROPHONE -> Mic
        AppPermission.CONTACTS -> Person
        AppPermission.PHONE -> Phone
        AppPermission.OVERLAY -> Layers
    }

    private fun icon(path: String): ImageVector =
        ImageVector.Builder(
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(
            pathData = addPathNodes(path),
            pathFillType = PathFillType.EvenOdd,
            fill = SolidColor(Color.Black)
        ).build()
}
