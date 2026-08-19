@file:Suppress("PackageDirectoryMismatch")

package androidx.compose.material.icons.filled

import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Compatibility aliases used only while validating the current native app.
 * Some icon names used by the UI are not provided by the Material Icons
 * dependency version pinned by the project.
 */
val Icons.Filled.Crown: ImageVector
    get() = Icons.Filled.AutoAwesome

val Icons.Filled.Users: ImageVector
    get() = Icons.Filled.Person
