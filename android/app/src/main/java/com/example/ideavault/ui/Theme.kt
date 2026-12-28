package com.example.ideavault.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable

/**
 * Simple Material3 theme. MaterialTheme's built-in color schemes are
 * good enough; no custom colors needed for this personal app.
 */
@Composable
fun IdeaVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(content = content)
}