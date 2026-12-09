/*
 * Copyright (C) 2021-2025 The FlorisBoard Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package dev.patrickgold.florisboard.app.apptheme

import android.app.Activity
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import dev.patrickgold.florisboard.app.AppTheme

/**
 * The one colour scheme of the app screens (fork customization #20, fix 1).
 *
 * The owner's decision: every app screen wears the design palette — cream #FFFEF1
 * background, #151412 text, deep blue #1656C3 and light blue #6BC5FF — the same fixed
 * colours the home / history / settings-top screens already paint by hand through the
 * dictate_home_* resources. Until now those screens were islands: everything around
 * them (the dictionary tab, the full settings list and its sub-screens, the setup
 * wizard, the stats screen, …) followed the generated Material scheme, which on the
 * owner's device is near-black, so one app showed two different faces.
 *
 * The scheme is therefore fixed here, in the one place every app activity themes
 * itself through ([FlorisAppTheme]): the [AppTheme] preference (auto / light / dark /
 * amoled) and the settings accent colour no longer recolour the app screens. That is
 * a deliberate trade, recorded in FIX1.md — if the owner ever wants the choice back,
 * this function is where it returns.
 *
 * The keyboard itself is NOT touched: the IME window has its own theme system
 * (the theme editor's schemes and its own accent colour), which never read this
 * scheme. The middle tones (containers, variants, outlines) are steps between the
 * cream and the text colour, so cards and rows keep the gentle separation the light
 * scheme had, and snackbars invert to the text colour with cream letters.
 */
private val DictateCreamColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF1656C3),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF6BC5FF),
    onPrimaryContainer = Color(0xFF151412),
    secondary = Color(0xFF1656C3),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFDCEBFD),
    onSecondaryContainer = Color(0xFF151412),
    tertiary = Color(0xFF4A7FB5),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9E8F8),
    onTertiaryContainer = Color(0xFF151412),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = Color(0xFFFFFEF1),
    onBackground = Color(0xFF151412),
    surface = Color(0xFFFFFEF1),
    onSurface = Color(0xFF151412),
    surfaceVariant = Color(0xFFF1EBD2),
    onSurfaceVariant = Color(0xFF59564C),
    outline = Color(0xFF8B8570),
    outlineVariant = Color(0xFFDCD6BC),
    scrim = Color(0xFF000000),
    inverseSurface = Color(0xFF151412),
    inverseOnSurface = Color(0xFFFFFEF1),
    inversePrimary = Color(0xFF6BC5FF),
    surfaceDim = Color(0xFFE3DCC0),
    surfaceBright = Color(0xFFFFFEF1),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFCF9EC),
    surfaceContainer = Color(0xFFF7F3DF),
    surfaceContainerHigh = Color(0xFFF1EBD2),
    surfaceContainerHighest = Color(0xFFEAE3C8),
)

@Composable
fun getColorScheme(
    theme: AppTheme,
): ColorScheme {
    // Fixed since #20 fix 1 (see DictateCreamColorScheme above): the app screens always
    // wear the design palette, whichever AppTheme is stored. The parameter stays so the
    // call sites keep their shape for the day the choice is wanted back.
    return DictateCreamColorScheme
}

fun ColorScheme.amoled(): ColorScheme {
    return this.copy(background = Color.Black, surface = Color.Black)
}

@Composable
fun FlorisAppTheme(
    theme: AppTheme,
    content: @Composable () -> Unit,
) {
    val colors = getColorScheme(theme = theme)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            // Both bars are transparent since enableEdgeToEdge() (6.5.1), which picks the icons by the system's
            // night mode; the app can be set otherwise, so its own theme decides for both. The app scheme is
            // always the light cream one since #20 fix 1, so the bar icons are always the dark-on-light set.
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = true
                isAppearanceLightNavigationBars = true
            }
        }
    }

    MaterialTheme(
        colorScheme = colors,
        typography = Typography,
        content = content,
    )
}
