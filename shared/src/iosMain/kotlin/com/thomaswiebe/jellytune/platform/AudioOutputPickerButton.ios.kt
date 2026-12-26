@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.thomaswiebe.jellytune.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thomaswiebe.jellytune.ui.theme.ThemeColors
import platform.AVKit.AVRoutePickerView
import platform.CoreGraphics.CGRectMake
import platform.UIKit.UIApplication
import platform.UIKit.UIButton
import platform.UIKit.UIControlEventTouchUpInside
import platform.UIKit.UIView
import platform.UIKit.UIWindow

private var routePickerView: AVRoutePickerView? = null

private fun activeWindow(): UIWindow? {
    val app = UIApplication.sharedApplication
    return app.keyWindow
        ?: app.windows.filterIsInstance<UIWindow>().firstOrNull { it.isKeyWindow() }
        ?: app.windows.filterIsInstance<UIWindow>().firstOrNull()
}

private fun findRouteButton(view: UIView): UIButton? {
    if (view is UIButton) return view
    for (child in view.subviews) {
        val childView = child as? UIView ?: continue
        findRouteButton(childView)?.let { return it }
    }
    return null
}

@Composable
actual fun AudioOutputPickerButton(modifier: Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.10f))
            .clickable {
                val window = activeWindow() ?: return@clickable
                val picker = routePickerView ?: AVRoutePickerView(
                    frame = CGRectMake(0.0, 0.0, 1.0, 1.0)
                ).also {
                    it.alpha = 0.01
                    routePickerView = it
                }
                if (picker.superview != window) {
                    window.addSubview(picker)
                    picker.layoutIfNeeded()
                }
                // AVRoutePickerView has no public open method: trigger its internal button.
                findRouteButton(picker)?.sendActionsForControlEvents(UIControlEventTouchUpInside)
            }
            .semantics { contentDescription = "Change audio output" },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Devices,
            contentDescription = null,
            tint = ThemeColors.accentBright,
            modifier = Modifier.size(17.dp)
        )
    }
}
