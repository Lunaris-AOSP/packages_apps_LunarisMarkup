/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package org.lunaris.markup.ui

import android.annotation.SuppressLint
import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

@Composable
fun MarkupTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val typography = remember(context) { systemTypography(context) }
    MaterialExpressiveTheme(
        colorScheme =
            if (isSystemInDarkTheme()) dynamicDarkColorScheme(context)
            else dynamicLightColorScheme(context),
        motionScheme = MotionScheme.expressive(),
        typography = typography,
        content = content,
    )
}

private fun systemTypography(context: Context): Typography {
    val base = Typography()
    val headline = context.deviceFont("config_headlineFontFamily", "config_headlineFontFamilyMedium")
    val body = context.deviceFont("config_bodyFontFamily", "config_bodyFontFamilyMedium")
    return base.copy(
        headlineSmall = base.headlineSmall.copy(fontFamily = headline),
        titleMedium = base.titleMedium.copy(fontFamily = headline),
        bodyLarge = base.bodyLarge.copy(fontFamily = body),
        bodyMedium = base.bodyMedium.copy(fontFamily = body),
        bodySmall = base.bodySmall.copy(fontFamily = body),
        labelLarge = base.labelLarge.copy(fontFamily = body),
        labelMedium = base.labelMedium.copy(fontFamily = body),
    )
}

@SuppressLint("DiscouragedApi")
private fun Context.deviceFont(regular: String, medium: String): FontFamily {
    fun family(name: String, fallback: String): DeviceFontFamilyName {
        val id = resources.getIdentifier(name, "string", "android")
        val configured = if (id != 0) resources.getString(id) else ""
        return DeviceFontFamilyName(configured.ifEmpty { fallback })
    }
    return FontFamily(
        Font(family(regular, "sans-serif"), FontWeight.Normal),
        Font(family(medium, "sans-serif-medium"), FontWeight.Medium),
    )
}
