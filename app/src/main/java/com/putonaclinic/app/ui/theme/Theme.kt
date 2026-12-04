package com.putonaclinic.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val IncomeGreen = Color(0xFF2E7D5B)
val ExpenseRed = Color(0xFFC2453B)

private val Light = lightColorScheme(
    primary = Color(0xFF00696E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFF9DF0F4),
    onPrimaryContainer = Color(0xFF002022),
    secondary = Color(0xFF4A6365),
    secondaryContainer = Color(0xFFCCE8E9),
    tertiary = Color(0xFF4D5F7D),
    tertiaryContainer = Color(0xFFD6E3FF),
    onTertiaryContainer = Color(0xFF071C36),
    background = Color(0xFFF7FAFA),
    surface = Color(0xFFF7FAFA),
)

private val Dark = darkColorScheme(
    primary = Color(0xFF80D4D9),
    onPrimary = Color(0xFF003739),
    primaryContainer = Color(0xFF004F53),
    onPrimaryContainer = Color(0xFF9DF0F4),
    secondary = Color(0xFFB1CBCD),
    secondaryContainer = Color(0xFF324B4D),
    tertiary = Color(0xFFB5C7EA),
    tertiaryContainer = Color(0xFF354764),
    onTertiaryContainer = Color(0xFFD6E3FF),
)

@Composable
fun ClinicTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (darkTheme) Dark else Light, content = content)
}
