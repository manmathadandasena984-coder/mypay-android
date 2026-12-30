package com.mypay.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Navy = Color(0xFF172F68)
private val Mint = Color(0xFF15A878)
private val Canvas = Color(0xFFF5F7FB)

@Composable
fun MyPayTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy,
            onPrimary = Color.White,
            secondary = Mint,
            background = Canvas,
            surface = Color.White,
            onSurface = Color(0xFF17233B),
            error = Color(0xFFB3261E)
        ),
        content = content
    )
}
