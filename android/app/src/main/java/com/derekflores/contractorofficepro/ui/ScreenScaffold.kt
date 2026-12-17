package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A pushed screen: iOS-style inline nav bar (round back button, centered title), canvas background, pinned bottom action. */
@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {},
                   bottomBar: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Scaffold(
        containerColor = Theme.colors.canvas,
        topBar = { NavBar(title, onBack, actions) },
        bottomBar = bottomBar,
    ) { padding -> Box(Modifier.fillMaxSize().padding(padding)) { content() } }
}
