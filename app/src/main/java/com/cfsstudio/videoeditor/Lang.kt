package com.cfsstudio.videoeditor

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

var bangla by mutableStateOf(false)

fun tr(en: String, bn: String) = if (bangla) bn else en
