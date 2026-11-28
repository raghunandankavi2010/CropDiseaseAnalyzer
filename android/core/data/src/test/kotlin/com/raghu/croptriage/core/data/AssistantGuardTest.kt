package com.raghu.croptriage.core.data

import com.raghu.croptriage.core.data.assistant.AssistantRepository
import org.junit.Assert.assertEquals
import org.junit.Test

class AssistantGuardTest {
    @Test fun trailingNumberIsNotJudgedWhileStreaming() {
        assertEquals("Spray ", AssistantRepository.completeNumbersOnly("Spray 2.5"))
        assertEquals("Spray 2.5 g", AssistantRepository.completeNumbersOnly("Spray 2.5 g"))
    }
}
