package com.fatih.photoeditor.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiOperationTest {
    @Test fun allStageEightToolsAreListedAndOnlyCutoutIsOffline() {
        assertEquals(8, AiOperation.entries.size)
        assertEquals(1, AiOperation.entries.count { !it.remote })
        assertTrue(AiOperation.entries.any { it == AiOperation.BACKGROUND_REMOVE })
        assertTrue(AiOperation.entries.any { it == AiOperation.OBJECT_REMOVE })
        assertTrue(AiOperation.entries.any { it == AiOperation.GENERATIVE_FILL })
        assertTrue(AiOperation.entries.any { it == AiOperation.PORTRAIT })
        assertTrue(AiOperation.entries.any { it == AiOperation.UPSCALE })
        assertTrue(AiOperation.entries.any { it == AiOperation.BACKGROUND_REPLACE })
        assertTrue(AiOperation.entries.any { it == AiOperation.RESTORE })
    }
}
