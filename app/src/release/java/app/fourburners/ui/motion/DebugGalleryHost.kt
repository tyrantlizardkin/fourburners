package app.fourburners.ui.motion

import androidx.compose.runtime.Composable

/** No gallery implementation or route is packaged in release builds. */
@Composable
fun DebugGalleryHost(open: Boolean, onClose: () -> Unit, content: @Composable () -> Unit) = content()
