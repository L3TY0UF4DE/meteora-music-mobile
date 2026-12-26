@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.thomaswiebe.jellytune.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.interop.UIKitView as LegacyUIKitView
import platform.AVKit.AVRoutePickerView

@Suppress("DEPRECATION")
@Composable
actual fun AudioOutputPickerButton(modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .semantics { contentDescription = "Change audio output" },
        contentAlignment = Alignment.Center
    ) {
        LegacyUIKitView(
            factory = {
                AVRoutePickerView().apply {
                    tintColor = platform.UIKit.UIColor.whiteColor
                    activeTintColor = platform.UIKit.UIColor.whiteColor
                    prioritizesVideoDevices = false
                    overrideUserInterfaceStyle = platform.UIKit.UIUserInterfaceStyle.UIUserInterfaceStyleDark
                    backgroundColor = platform.UIKit.UIColor.clearColor
                    opaque = false
                }
            },
            modifier = Modifier.size(26.dp),
            background = Color.Transparent
        )
    }
}
