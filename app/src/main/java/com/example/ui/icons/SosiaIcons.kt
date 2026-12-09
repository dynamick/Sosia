package com.example.ui.icons

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun sosiaIcon(
    name: String,
    vararg paths: String,
    autoMirror: Boolean = false
): ImageVector {
    val builder = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror
    )
    paths.forEach { d ->
        builder.addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            pathFillType = PathFillType.NonZero,
            fill = SolidColor(Color.Black)
        )
    }
    return builder.build()
}

// --- AutoMirrored Filled ---

private var _chat: ImageVector? = null
val Icons.AutoMirrored.Filled.Chat: ImageVector
    get() = _chat ?: sosiaIcon(
        name = "AutoMirrored.Filled.Chat",
        "M20,2H4C2.9,2 2.01,2.9 2.01,4L2,22l4,-4h14c1.1,0 2,-0.9 2,-2V4C22,2.9 21.1,2 20,2zM6,9h12v2H6V9zM14,14H6v-2h8V14zM18,8H6V6h12V8z",
        autoMirror = true
    ).also { _chat = it }

private var _logout: ImageVector? = null
val Icons.AutoMirrored.Filled.Logout: ImageVector
    get() = _logout ?: sosiaIcon(
        name = "AutoMirrored.Filled.Logout",
        "M17,7l-1.41,1.41L18.17,11H8v2h10.17l-2.58,2.58L17,17l5,-5zM4,5h8V3H4c-1.1,0 -2,0.9 -2,2v14c0,1.1 0.9,2 2,2h8v-2H4V5z",
        autoMirror = true
    ).also { _logout = it }

// --- Filled (also covers Icons.Default) ---

private var _adminPanelSettings: ImageVector? = null
val Icons.Filled.AdminPanelSettings: ImageVector
    get() = _adminPanelSettings ?: sosiaIcon(
        name = "Filled.AdminPanelSettings",
        "M17,11c0.34,0 0.67,0.04 1,0.09V6.27L10.5,3L3,6.27v4.91c0,4.54 3.2,8.79 7.5,9.82c0.55,-0.13 1.08,-0.32 1.6,-0.55C11.41,19.47 11,18.28 11,17C11,13.69 13.69,11 17,11z",
        "M17,13c-2.21,0 -4,1.79 -4,4c0,2.21 1.79,4 4,4s4,-1.79 4,-4C21,14.79 19.21,13 17,13zM17,14.38c0.62,0 1.12,0.51 1.12,1.12s-0.51,1.12 -1.12,1.12s-1.12,-0.51 -1.12,-1.12S16.38,14.38 17,14.38zM17,19.75c-0.93,0 -1.74,-0.46 -2.24,-1.17c0.05,-0.72 1.51,-1.08 2.24,-1.08s2.19,0.36 2.24,1.08C18.74,19.29 17.93,19.75 17,19.75z"
    ).also { _adminPanelSettings = it }

private var _autoAwesome: ImageVector? = null
val Icons.Filled.AutoAwesome: ImageVector
    get() = _autoAwesome ?: sosiaIcon(
        name = "Filled.AutoAwesome",
        "M19,9l1.25,-2.75L23,5l-2.75,-1.25L19,1l-1.25,2.75L15,5l2.75,1.25L19,9zM11.5,9.5L9,4L6.5,9.5L1,12l5.5,2.5L9,20l2.5,-5.5L17,12L11.5,9.5zM19,15l-1.25,2.75L15,19l2.75,1.25L19,23l1.25,-2.75L23,19l-2.75,-1.25L19,15z"
    ).also { _autoAwesome = it }

private var _autoGraph: ImageVector? = null
val Icons.Filled.AutoGraph: ImageVector
    get() = _autoGraph ?: sosiaIcon(
        name = "Filled.AutoGraph",
        "M14.06,9.94L12,9l2.06,-0.94L15,6l0.94,2.06L18,9l-2.06,0.94L15,12L14.06,9.94zM4,14l0.94,-2.06L7,11L4.94,10.06L4,8l-0.94,2.06L1,11l2.06,0.94L4,14zM8.5,9l1.09,-2.41L12,5.5L9.59,4.41L8.5,2L7.41,4.41L5,5.5l2.41,1.09L8.5,9zM4.5,20.5l6,-6.01l4,4L23,8.93l-1.41,-1.41l-7.09,7.97l-4,-4L3,19L4.5,20.5z"
    ).also { _autoGraph = it }

private var _block: ImageVector? = null
val Icons.Filled.Block: ImageVector
    get() = _block ?: sosiaIcon(
        name = "Filled.Block",
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-4.42 3.58,-8 8,-8 1.85,0 3.55,0.63 4.9,1.69L5.69,16.9C4.63,15.55 4,13.85 4,12zM12,20c-1.85,0 -3.55,-0.63 -4.9,-1.69L18.31,7.1C19.37,8.45 20,10.15 20,12c0,4.42 -3.58,8 -8,8z"
    ).also { _block = it }

private var _cake: ImageVector? = null
val Icons.Filled.Cake: ImageVector
    get() = _cake ?: sosiaIcon(
        name = "Filled.Cake",
        "M12,6c1.11,0 2,-0.9 2,-2 0,-0.38 -0.1,-0.73 -0.29,-1.03L12,0l-1.71,2.97c-0.19,0.3 -0.29,0.65 -0.29,1.03 0,1.1 0.9,2 2,2zM16.6,16l-1.07,-1.07 -1.08,1.07c-1.3,1.3 -3.58,1.31 -4.89,0l-1.07,-1.07L7.4,16c-0.63,0.63 -1.49,1 -2.4,1v4c0,0.55 0.45,1 1,1h12c0.55,0 1,-0.45 1,-1v-4c-0.91,0 -1.77,-0.37 -2.4,-1zM18,9h-5V7h-2v2H6c-1.66,0 -3,1.34 -3,3v1.54c0,1.08 0.88,1.96 1.96,1.96 0.52,0 1.02,-0.2 1.38,-0.57l2.14,-2.13 2.13,2.13c0.74,0.74 2.03,0.74 2.77,0l2.14,-2.13 2.13,2.13c0.37,0.37 0.86,0.57 1.38,0.57 1.08,0 1.96,-0.88 1.96,-1.96V12C21,10.34 19.66,9 18,9z"
    ).also { _cake = it }

private var _cameraAlt: ImageVector? = null
val Icons.Filled.CameraAlt: ImageVector
    get() = _cameraAlt ?: sosiaIcon(
        name = "Filled.CameraAlt",
        "M12,15.2a3.2,3.2 0 1,0 0,-6.4a3.2,3.2 0 1,0 0,6.4z",
        "M9,2L7.17,4H4c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V6c0,-1.1 -0.9,-2 -2,-2h-3.17L15,2H9zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5z"
    ).also { _cameraAlt = it }

private var _chatBubble: ImageVector? = null
val Icons.Filled.ChatBubble: ImageVector
    get() = _chatBubble ?: sosiaIcon(
        name = "Filled.ChatBubble",
        "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2z"
    ).also { _chatBubble = it }

private var _chatBubbleOutline: ImageVector? = null
val Icons.Filled.ChatBubbleOutline: ImageVector
    get() = _chatBubbleOutline ?: sosiaIcon(
        name = "Filled.ChatBubbleOutline",
        "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM20,16H6l-2,2V4h16v12z"
    ).also { _chatBubbleOutline = it }

private var _deleteForever: ImageVector? = null
val Icons.Filled.DeleteForever: ImageVector
    get() = _deleteForever ?: sosiaIcon(
        name = "Filled.DeleteForever",
        "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8.46,11.88l1.41,-1.41L12,12.59l2.12,-2.12 1.41,1.41L13.41,14l2.12,2.12 -1.41,1.41L12,15.41l-2.12,2.12 -1.41,-1.41L10.59,14l-2.13,-2.12zM15.5,4l-1,-1h-5l-1,1H5v2h14V4z"
    ).also { _deleteForever = it }

private var _deleteOutline: ImageVector? = null
val Icons.Filled.DeleteOutline: ImageVector
    get() = _deleteOutline ?: sosiaIcon(
        name = "Filled.DeleteOutline",
        "M6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8,9h8v10H8V9zM15.5,4l-1,-1h-5l-1,1H5v2h14V4h-3.5z"
    ).also { _deleteOutline = it }

private var _explore: ImageVector? = null
val Icons.Filled.Explore: ImageVector
    get() = _explore ?: sosiaIcon(
        name = "Filled.Explore",
        "M12,10.9c-0.61,0 -1.1,0.49 -1.1,1.1s0.49,1.1 1.1,1.1c0.61,0 1.1,-0.49 1.1,-1.1s-0.49,-1.1 -1.1,-1.1zM12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM14.19,14.19L6,18l3.81,-8.19L18,6l-3.81,8.19z"
    ).also { _explore = it }

private var _faceRetouchingNatural: ImageVector? = null
val Icons.Filled.FaceRetouchingNatural: ImageVector
    get() = _faceRetouchingNatural ?: sosiaIcon(
        name = "Filled.FaceRetouchingNatural",
        "M9,13m-1.25,0a1.25,1.25 0 1,1 2.5,0a1.25,1.25 0 1,1 -2.5,0",
        "M20.77,8.58l-0.92,2.01c0.09,0.46 0.15,0.93 0.15,1.41c0,4.41 -3.59,8 -8,8s-8,-3.59 -8,-8c0,-0.05 0.01,-0.1 0,-0.14c2.6,-0.98 4.69,-2.99 5.74,-5.55C11.58,8.56 14.37,10 17.5,10c0.45,0 0.89,-0.04 1.33,-0.1l-0.6,-1.32l-0.88,-1.93l-1.93,-0.88l-2.79,-1.27l2.79,-1.27l0.71,-0.32C14.87,2.33 13.47,2 12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10c0,-1.47 -0.33,-2.87 -0.9,-4.13L20.77,8.58z",
        "M15,13m-1.25,0a1.25,1.25 0 1,1 2.5,0a1.25,1.25 0 1,1 -2.5,0",
        "M20.6,5.6L19.5,8l-1.1,-2.4L16,4.5l2.4,-1.1L19.5,1l1.1,2.4L23,4.5L20.6,5.6z"
    ).also { _faceRetouchingNatural = it }

private var _flag: ImageVector? = null
val Icons.Filled.Flag: ImageVector
    get() = _flag ?: sosiaIcon(
        name = "Filled.Flag",
        "M14.4,6L14,4H5v17h2v-7h5.6l0.4,2h7V6z"
    ).also { _flag = it }

private var _gridOn: ImageVector? = null
val Icons.Filled.GridOn: ImageVector
    get() = _gridOn ?: sosiaIcon(
        name = "Filled.GridOn",
        "M20,2H4c-1.1,0 -2,0.9 -2,2v16c0,1.1 0.9,2 2,2h16c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM8,20H4v-4h4v4zM8,14H4v-4h4v4zM8,8H4V4h4v4zM14,20h-4v-4h4v4zM14,14h-4v-4h4v4zM14,8h-4V4h4v4zM20,20h-4v-4h4v4zM20,14h-4v-4h4v4zM20,8h-4V4h4v4z"
    ).also { _gridOn = it }

private var _localFireDepartment: ImageVector? = null
val Icons.Filled.LocalFireDepartment: ImageVector
    get() = _localFireDepartment ?: sosiaIcon(
        name = "Filled.LocalFireDepartment",
        "M13.5,0.67s0.74,2.65 0.74,4.8c0,2.06 -1.35,3.73 -3.41,3.73 -2.07,0 -3.63,-1.67 -3.63,-3.73l0.03,-0.36C5.21,7.51 4,10.62 4,14c0,4.42 3.58,8 8,8s8,-3.58 8,-8C20,8.61 17.41,3.8 13.5,0.67zM11.71,19c-1.78,0 -3.22,-1.4 -3.22,-3.14 0,-1.62 1.05,-2.76 2.81,-3.12 1.77,-0.36 3.6,-1.21 4.62,-2.58 0.39,1.29 0.59,2.65 0.59,4.04 0,2.65 -2.15,4.8 -4.8,4.8z"
    ).also { _localFireDepartment = it }

private var _memory: ImageVector? = null
val Icons.Filled.Memory: ImageVector
    get() = _memory ?: sosiaIcon(
        name = "Filled.Memory",
        "M15,9H9v6h6V9zM13,13h-2v-2h2v2zM21,11V9h-2V7c0,-1.1 -0.9,-2 -2,-2h-2V3h-2v2h-2V3H9v2H7c-1.1,0 -2,0.9 -2,2v2H3v2h2v2H3v2h2v2c0,1.1 0.9,2 2,2h2v2h2v-2h2v2h2v-2h2c1.1,0 2,-0.9 2,-2v-2h2v-2h-2v-2h2zM17,17H7V7h10v10z"
    ).also { _memory = it }

private var _myLocation: ImageVector? = null
val Icons.Filled.MyLocation: ImageVector
    get() = _myLocation ?: sosiaIcon(
        name = "Filled.MyLocation",
        "M12,8c-2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4 -1.79,-4 -4,-4zM20.94,11c-0.46,-4.17 -3.77,-7.48 -7.94,-7.94V1h-2v2.06C6.83,3.52 3.52,6.83 3.06,11H1v2h2.06c0.46,4.17 3.77,7.48 7.94,7.94V23h2v-2.06c4.17,-0.46 7.48,-3.77 7.94,-7.94H23v-2h-2.06zM12,19c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z"
    ).also { _myLocation = it }

private var _notificationsActive: ImageVector? = null
val Icons.Filled.NotificationsActive: ImageVector
    get() = _notificationsActive ?: sosiaIcon(
        name = "Filled.NotificationsActive",
        "M7.58,4.08L6.15,2.65C3.75,4.48 2.17,7.3 2.03,10.5h2c0.15,-2.65 1.51,-4.97 3.55,-6.42zM19.97,10.5h2c-0.15,-3.2 -1.73,-6.02 -4.12,-7.85l-1.42,1.43c2.02,1.45 3.39,3.77 3.54,6.42zM18,11c0,-3.07 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1l-2,-2v-5zM12,22c0.14,0 0.27,-0.01 0.4,-0.04 0.65,-0.14 1.18,-0.58 1.44,-1.18 0.1,-0.24 0.15,-0.5 0.15,-0.78h-4c0.01,1.1 0.9,2 2.01,2z"
    ).also { _notificationsActive = it }

private var _palette: ImageVector? = null
val Icons.Filled.Palette: ImageVector
    get() = _palette ?: sosiaIcon(
        name = "Filled.Palette",
        "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5 0,-0.39 -0.15,-0.74 -0.39,-1.01 -0.23,-0.26 -0.38,-0.61 -0.38,-0.99 0,-0.83 0.67,-1.5 1.5,-1.5H16c2.76,0 5,-2.24 5,-5 0,-4.42 -4.03,-8 -9,-8zM6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12zM9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8zM14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8zM17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z"
    ).also { _palette = it }

private var _people: ImageVector? = null
val Icons.Filled.People: ImageVector
    get() = _people ?: sosiaIcon(
        name = "Filled.People",
        "M16,11c1.66,0 2.99,-1.34 2.99,-3S17.66,5 16,5c-1.66,0 -3,1.34 -3,3s1.34,3 3,3zM8,11c1.66,0 2.99,-1.34 2.99,-3S9.66,5 8,5C6.34,5 5,6.34 5,8s1.34,3 3,3zM8,13c-2.33,0 -7,1.17 -7,3.5V19h14v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5zM16,13c-0.29,0 -0.62,0.02 -0.97,0.05 1.16,0.84 1.97,1.97 1.97,3.45V19h6v-2.5c0,-2.33 -4.67,-3.5 -7,-3.5z"
    ).also { _people = it }

private var _photoLibrary: ImageVector? = null
val Icons.Filled.PhotoLibrary: ImageVector
    get() = _photoLibrary ?: sosiaIcon(
        name = "Filled.PhotoLibrary",
        "M22,16V4c0,-1.1 -0.9,-2 -2,-2H8c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2zM11,12l2.03,2.71L16,11l4,5H8l3,-4zM2,6v14c0,1.1 0.9,2 2,2h14v-2H4V6H2z"
    ).also { _photoLibrary = it }

private var _playCircle: ImageVector? = null
val Icons.Filled.PlayCircle: ImageVector
    get() = _playCircle ?: sosiaIcon(
        name = "Filled.PlayCircle",
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10S17.52,2 12,2zM9.5,16.5v-9l7,4.5L9.5,16.5z"
    ).also { _playCircle = it }

private var _privacyTip: ImageVector? = null
val Icons.Filled.PrivacyTip: ImageVector
    get() = _privacyTip ?: sosiaIcon(
        name = "Filled.PrivacyTip",
        "M12,1L3,5v6c0,5.55 3.84,10.74 9,12c5.16,-1.26 9,-6.45 9,-12V5L12,1L12,1zM11,7h2v2h-2V7zM11,11h2v6h-2V11z"
    ).also { _privacyTip = it }

private var _psychology: ImageVector? = null
val Icons.Filled.Psychology: ImageVector
    get() = _psychology ?: sosiaIcon(
        name = "Filled.Psychology",
        "M13,8.57c-0.79,0 -1.43,0.64 -1.43,1.43s0.64,1.43 1.43,1.43s1.43,-0.64 1.43,-1.43S13.79,8.57 13,8.57z",
        "M13,3C9.25,3 6.2,5.94 6.02,9.64L4.1,12.2C3.85,12.53 4.09,13 4.5,13H6v3c0,1.1 0.9,2 2,2h1v3h7v-4.68c2.36,-1.12 4,-3.53 4,-6.32C20,6.13 16.87,3 13,3zM16,10c0,0.13 -0.01,0.26 -0.02,0.39l0.83,0.66c0.08,0.06 0.1,0.16 0.05,0.25l-0.8,1.39c-0.05,0.09 -0.16,0.12 -0.24,0.09l-0.99,-0.4c-0.21,0.16 -0.43,0.29 -0.67,0.39L14,13.83c-0.01,0.1 -0.1,0.17 -0.2,0.17h-1.6c-0.1,0 -0.18,-0.07 -0.2,-0.17l-0.15,-1.06c-0.25,-0.1 -0.47,-0.23 -0.68,-0.39l-0.99,0.4c-0.09,0.03 -0.2,0 -0.25,-0.09l-0.8,-1.39c-0.05,-0.08 -0.03,-0.19 0.05,-0.25l0.84,-0.66C10.01,10.26 10,10.13 10,10c0,-0.13 0.02,-0.27 0.04,-0.39L9.19,8.95c-0.08,-0.06 -0.1,-0.16 -0.05,-0.26l0.8,-1.38c0.05,-0.09 0.15,-0.12 0.24,-0.09l1,0.4c0.2,-0.15 0.43,-0.29 0.67,-0.39l0.15,-1.06C12.02,6.07 12.1,6 12.2,6h1.6c0.1,0 0.18,0.07 0.2,0.17l0.15,1.06c0.24,0.1 0.46,0.23 0.67,0.39l1,-0.4c0.09,-0.03 0.2,0 0.24,0.09l0.8,1.38c0.05,0.09 0.03,0.2 -0.05,0.26l-0.85,0.66C15.99,9.73 16,9.86 16,10z"
    ).also { _psychology = it }

private var _public: ImageVector? = null
val Icons.Filled.Public: ImageVector
    get() = _public ?: sosiaIcon(
        name = "Filled.Public",
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM11,19.93c-3.95,-0.49 -7,-3.85 -7,-7.93 0,-0.62 0.08,-1.21 0.21,-1.79L9,15v1c0,1.1 0.9,2 2,2v1.93zM17.9,17.39c-0.26,-0.81 -1,-1.39 -1.9,-1.39h-1v-3c0,-0.55 -0.45,-1 -1,-1H8v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41c2.93,1.19 5,4.06 5,7.41 0,2.08 -0.8,3.97 -2.1,5.39z"
    ).also { _public = it }

private var _removeRedEye: ImageVector? = null
val Icons.Filled.RemoveRedEye: ImageVector
    get() = _removeRedEye ?: sosiaIcon(
        name = "Filled.RemoveRedEye",
        "M12,4.5C7,4.5 2.73,7.61 1,12c1.73,4.39 6,7.5 11,7.5s9.27,-3.11 11,-7.5c-1.73,-4.39 -6,-7.5 -11,-7.5zM12,17c-2.76,0 -5,-2.24 -5,-5s2.24,-5 5,-5 5,2.24 5,5 -2.24,5 -5,5zM12,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3 3,-1.34 3,-3 -1.34,-3 -3,-3z"
    ).also { _removeRedEye = it }

private var _shield: ImageVector? = null
val Icons.Filled.Shield: ImageVector
    get() = _shield ?: sosiaIcon(
        name = "Filled.Shield",
        "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4z"
    ).also { _shield = it }

private var _spa: ImageVector? = null
val Icons.Filled.Spa: ImageVector
    get() = _spa ?: sosiaIcon(
        name = "Filled.Spa",
        "M8.55,12c-1.07,-0.71 -2.25,-1.27 -3.53,-1.61 1.28,0.34 2.46,0.9 3.53,1.61zM15.45,12c1.07,-0.71 2.25,-1.27 3.53,-1.61 -1.28,0.34 -2.46,0.9 -3.53,1.61zM15.49,9.63c-0.18,-2.79 -1.31,-5.51 -3.43,-7.63 -2.14,2.14 -3.32,4.86 -3.55,7.63 1.28,0.68 2.46,1.56 3.49,2.63 1.03,-1.06 2.21,-1.94 3.49,-2.63zM12,15.45C9.85,12.17 6.18,10 2,10c0,5.32 3.36,9.82 8.03,11.49 0.63,0.23 1.29,0.4 1.97,0.51 0.68,-0.12 1.33,-0.29 1.97,-0.51C18.64,19.82 22,15.32 22,10c-4.18,0 -7.85,2.17 -10,5.45z"
    ).also { _spa = it }

private var _swapHoriz: ImageVector? = null
val Icons.Filled.SwapHoriz: ImageVector
    get() = _swapHoriz ?: sosiaIcon(
        name = "Filled.SwapHoriz",
        "M6.99,11L3,15l3.99,4v-3H14v-2H6.99v-3zM21,9l-3.99,-4v3H10v2h7.01v3L21,9z"
    ).also { _swapHoriz = it }

private var _tune: ImageVector? = null
val Icons.Filled.Tune: ImageVector
    get() = _tune ?: sosiaIcon(
        name = "Filled.Tune",
        "M3,17v2h6v-2H3zM3,5v2h10V5H3zM13,21v-2h8v-2h-8v-2h-2v6h2zM7,9v2H3v2h4v2h2V9H7zM21,13v-2H11v2h10zM15,9h2V7h4V5h-4V3h-2v6z"
    ).also { _tune = it }

private var _verifiedUser: ImageVector? = null
val Icons.Filled.VerifiedUser: ImageVector
    get() = _verifiedUser ?: sosiaIcon(
        name = "Filled.VerifiedUser",
        "M12,1L3,5v6c0,5.55 3.84,10.74 9,12 5.16,-1.26 9,-6.45 9,-12V5l-9,-4zM10,17l-4,-4 1.41,-1.41L10,14.17l6.59,-6.59L18,9l-8,8z"
    ).also { _verifiedUser = it }

private var _warningAmber: ImageVector? = null
val Icons.Filled.WarningAmber: ImageVector
    get() = _warningAmber ?: sosiaIcon(
        name = "Filled.WarningAmber",
        "M12,5.99L19.53,19H4.47L12,5.99M12,2L1,21h22L12,2L12,2z",
        "M13,16h-2v2h2V16z",
        "M13,10h-2v4h2V10z"
    ).also { _warningAmber = it }

private var _work: ImageVector? = null
val Icons.Filled.Work: ImageVector
    get() = _work ?: sosiaIcon(
        name = "Filled.Work",
        "M20,6h-4V4c0,-1.11 -0.89,-2 -2,-2h-4c-1.11,0 -2,0.89 -2,2v2H4c-1.11,0 -1.99,0.89 -1.99,2L2,19c0,1.11 0.89,2 2,2h16c1.11,0 2,-0.89 2,-2V8c0,-1.11 -0.89,-2 -2,-2zM14,6h-4V4h4v2z"
    ).also { _work = it }

private var _workspacePremium: ImageVector? = null
val Icons.Filled.WorkspacePremium: ImageVector
    get() = _workspacePremium ?: sosiaIcon(
        name = "Filled.WorkspacePremium",
        "M9.68,13.69L12,11.93l2.31,1.76l-0.88,-2.85L15.75,9h-2.84L12,6.19L11.09,9H8.25l2.31,1.84L9.68,13.69zM20,10c0,-4.42 -3.58,-8 -8,-8s-8,3.58 -8,8c0,2.03 0.76,3.87 2,5.28V23l6,-2l6,2v-7.72C19.24,13.87 20,12.03 20,10zM12,4c3.31,0 6,2.69 6,6s-2.69,6 -6,6s-6,-2.69 -6,-6S8.69,4 12,4zM12,19l-4,1.02v-3.1C9.18,17.6 10.54,18 12,18s2.82,-0.4 4,-1.08v3.1L12,19z"
    ).also { _workspacePremium = it }

// --- Outlined ---

private var _outlinedChatBubbleOutline: ImageVector? = null
val Icons.Outlined.ChatBubbleOutline: ImageVector
    get() = _outlinedChatBubbleOutline ?: sosiaIcon(
        name = "Outlined.ChatBubbleOutline",
        "M20,2H4c-1.1,0 -2,0.9 -2,2v18l4,-4h14c1.1,0 2,-0.9 2,-2V4c0,-1.1 -0.9,-2 -2,-2zM20,16H6l-2,2V4h16v12z"
    ).also { _outlinedChatBubbleOutline = it }

private var _outlinedFaceRetouchingNatural: ImageVector? = null
val Icons.Outlined.FaceRetouchingNatural: ImageVector
    get() = _outlinedFaceRetouchingNatural ?: sosiaIcon(
        name = "Outlined.FaceRetouchingNatural",
        "M19.89,10.75C19.96,11.16 20,11.57 20,12c0,4.41 -3.59,8 -8,8s-8,-3.59 -8,-8c0,-0.05 0.01,-0.1 0,-0.14c2.6,-0.98 4.69,-2.99 5.74,-5.55C11.58,8.56 14.37,10 17.5,10c0.45,0 0.89,-0.04 1.33,-0.1l-0.6,-1.32l-0.88,-1.93l-1.93,-0.88l-2.79,-1.27l2.79,-1.27l0.71,-0.32C14.87,2.33 13.47,2 12,2C6.48,2 2,6.48 2,12s4.48,10 10,10s10,-4.48 10,-10c0,-1.47 -0.33,-2.87 -0.9,-4.13L19.89,10.75z",
        "M9,13m-1.25,0a1.25,1.25 0 1,1 2.5,0a1.25,1.25 0 1,1 -2.5,0",
        "M15,13m-1.25,0a1.25,1.25 0 1,1 2.5,0a1.25,1.25 0 1,1 -2.5,0",
        "M20.6,5.6L19.5,8l-1.1,-2.4L16,4.5l2.4,-1.1L19.5,1l1.1,2.4L23,4.5L20.6,5.6z"
    ).also { _outlinedFaceRetouchingNatural = it }

private var _outlinedPublic: ImageVector? = null
val Icons.Outlined.Public: ImageVector
    get() = _outlinedPublic ?: sosiaIcon(
        name = "Outlined.Public",
        "M12,2C6.48,2 2,6.48 2,12s4.48,10 10,10 10,-4.48 10,-10S17.52,2 12,2zM4,12c0,-0.61 0.08,-1.21 0.21,-1.78L8.99,15v1c0,1.1 0.9,2 2,2v1.93C7.06,19.43 4,16.07 4,12zM17.89,17.4c-0.26,-0.81 -1,-1.4 -1.9,-1.4h-1v-3c0,-0.55 -0.45,-1 -1,-1h-6v-2h2c0.55,0 1,-0.45 1,-1V7h2c1.1,0 2,-0.9 2,-2v-0.41C17.92,5.77 20,8.65 20,12c0,2.08 -0.81,3.98 -2.11,5.4z"
    ).also { _outlinedPublic = it }
