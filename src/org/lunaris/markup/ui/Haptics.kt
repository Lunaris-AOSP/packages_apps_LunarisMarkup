/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup.ui

import android.view.HapticFeedbackConstants
import android.view.View

internal fun View.tick() = performHapticFeedback(HapticFeedbackConstants.SEGMENT_TICK)

internal fun View.grab() = performHapticFeedback(HapticFeedbackConstants.GESTURE_START)

internal fun View.confirm() = performHapticFeedback(HapticFeedbackConstants.CONFIRM)
