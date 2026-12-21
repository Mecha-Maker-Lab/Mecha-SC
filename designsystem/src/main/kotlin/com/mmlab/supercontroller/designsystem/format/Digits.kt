package com.mmlab.supercontroller.designsystem.format

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** الأرقام لاتينية دائمًا في كل اللغات (String.format مع العربية والأردية يعطي ٠١٢ أو ۰۱۲). */
fun String.latinDigits(): String = buildString(length) {
    for (ch in this@latinDigits) {
        append(
            when (ch) {
                in '\u0660'..'\u0669' -> '0' + (ch - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (ch - '\u06F0')
                else -> ch
            },
        )
    }
}

/** stringResource مع وسائط، بأرقام لاتينية. */
@Composable
fun latinString(@StringRes id: Int, vararg args: Any): String = stringResource(id, *args).latinDigits()
