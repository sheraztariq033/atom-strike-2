package com.example.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics

fun Modifier.statusLiveRegion(mode: LiveRegionMode): Modifier =
    semantics(mergeDescendants = true) {
        liveRegion = mode
    }
