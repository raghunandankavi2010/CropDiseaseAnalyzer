package com.raghu.croptriage.core.data

import com.raghu.croptriage.core.data.kb.KnowledgeBase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQueryTest {
    @Test fun wordsBecomeOredPrefixes() {
        assertEquals("yellow* OR spots*", KnowledgeBase.ftsQuery("Yellow spots"))
    }

    @Test fun ftsSyntaxIsStripped() {
        assertEquals("leaf* OR near* OR curl*", KnowledgeBase.ftsQuery("leaf\" NEAR/2 -curl*"))
    }

    @Test fun indicScriptIsKept() {
        assertEquals("ಎಲೆ* OR ಕಲೆ*", KnowledgeBase.ftsQuery("ಎಲೆ ಕಲೆ"))
    }

    @Test fun nothingUsefulGivesNull() {
        assertNull(KnowledgeBase.ftsQuery(" ? ! a "))
    }
}
