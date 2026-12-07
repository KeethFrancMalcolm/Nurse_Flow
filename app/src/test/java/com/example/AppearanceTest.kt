package com.example

import com.example.ui.theme.AppearanceMode
import com.example.ui.theme.resolveAppearance
import org.junit.Assert.assertEquals
import org.junit.Test

class AppearanceTest {
    @Test
    fun allAppearanceAndDynamicCombinations() {
        val switches = listOf(false, true)
        for (mode in AppearanceMode.entries) {
            for (systemDark in switches) for (dynamic in switches) for (supported in switches) {
                val result = resolveAppearance(mode, systemDark, dynamic, supported)
                val expectedDark = mode in listOf(AppearanceMode.DARK, AppearanceMode.AMOLED) ||
                    mode == AppearanceMode.SYSTEM && systemDark
                assertEquals(expectedDark, result.dark)
                assertEquals(mode == AppearanceMode.AMOLED, result.amoled)
                assertEquals(dynamic && supported, result.dynamic)
            }
        }
    }
}
