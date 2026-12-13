package com.transport.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Colors = lightColorScheme(primary = Color(0xFFC2410C), onPrimary = Color.White)

@Composable
fun TransportTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = Colors, content = content)
