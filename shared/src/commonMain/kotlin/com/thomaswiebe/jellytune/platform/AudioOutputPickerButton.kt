package com.thomaswiebe.jellytune.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Native audio-output route picker button. iOS hosts AVRoutePickerView. */
@Composable
expect fun AudioOutputPickerButton(modifier: Modifier = Modifier)
