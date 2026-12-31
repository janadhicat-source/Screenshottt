package com.example

import com.example.data.live.LivePromptBuilder
import com.example.data.live.SinhalaSpokenDatabase
import com.example.data.model.ChatMessage
import com.example.data.model.CompanionPersona
import com.example.data.model.MessageRole
import com.example.data.model.SinhalaCategory
import com.example.data.model.SinhalaPhraseEntry
import com.example.data.model.SpokenLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionAndSinhalaUnitTest {

    @Test
    fun sinhalaDatabaseHasRichCoverageAcrossAllBuiltInCategories() {
        val entries = SinhalaSpokenDatabase.entries
        assertTrue("Expected large Sinhala database", entries.size >= 70)
        assertEquals(entries.size, entries.map { it.id }.distinct().size)

        val expectedCategories = SinhalaCategory.entries.filter { it != SinhalaCategory.CUSTOM }
        expectedCategories.forEach { cat ->
            val count = entries.count { it.category == cat }
            assertTrue("Category $cat should have multiple entries", count >= 8)
        }
        entries.forEach { entry ->
            assertTrue(entry.sinhala.isNotBlank())
            assertTrue(entry.singlish.isNotBlank())
            assertTrue(entry.englishMeaning.isNotBlank())
            assertTrue(entry.pronunciationTip.isNotBlank())
        }
    }

    @Test
    fun sinhalaTrainingPromptIncludesWordBoundaryRulesAndCustomSlang() {
        val custom = SinhalaPhraseEntry(
            id = "custom_1",
            category = SinhalaCategory.CUSTOM,
            sinhala = "අඩෝ මරුනේ!",
            singlish = "ado marunee",
            englishMeaning = "Whoa awesome!",
            pronunciationTip = "Crisp start and long -nee ending.",
            customId = 1L
        )
        val prompt = SinhalaSpokenDatabase.buildSinhalaTrainingPrompt(
            customPhrases = listOf(custom),
            rotationSeed = 3
        )
        assertTrue(prompt.contains("START EVERY WORD CLEANLY"))
        assertTrue(prompt.contains("FINISH EVERY WORD COMPLETELY"))
        assertTrue(prompt.contains("HAL-KIRIMA"))
        assertTrue(prompt.contains("අඩෝ මරුනේ!"))
    }

    @Test
    fun proactiveScenarioPickerAvoidsRepeatingRecentScenarios() {
        val recent = listOf(4, 5, 6, 7, 8)
        val picked = LivePromptBuilder.pickFreshScenarioIndex(
            triggerCount = 2,
            ignoredStreak = 1,
            clingyFlirtyEnabled = true,
            hasNewScreen = false,
            hasMemories = false,
            recentScenarioIds = recent
        )
        assertFalse("Picked scenario $picked should not repeat recent list", picked in recent)
    }

    @Test
    fun promptBuilderEnforcesAntiRepetitionAndContinuity() {
        val recentReplies = listOf(
            "Hey, why are you ignoring me right now?",
            "මොකද අනේ කරන්නේ?"
        )
        val turnCue = LivePromptBuilder.buildPersonaTurnReminder(
            persona = CompanionPersona.BEST_FRIEND,
            clingyFlirtyEnabled = true,
            companionName = "Maya",
            userNickname = "Janadhi",
            turnIndex = 1,
            recentAssistantReplies = recentReplies
        )
        assertTrue(turnCue.contains("ANTI-REPETITION LOCK"))
        assertTrue(turnCue.contains("ignoring me right now"))

        val contextPrompt = LivePromptBuilder.buildCompanionContextPrompt(
            companionName = "Maya",
            userNickname = "Janadhi",
            affectionLevel = 78,
            clingyFlirtyEnabled = true,
            memories = emptyList(),
            recentMessages = listOf(
                ChatMessage(role = MessageRole.USER, content = "Just had iced coffee"),
                ChatMessage(role = MessageRole.ASSISTANT, content = "Ooh save me a sip!")
            )
        )
        assertTrue(contextPrompt.contains("RECENT CONVERSATION CONTINUITY"))
        assertTrue(contextPrompt.contains("Just had iced coffee"))

        val sysPrompt = LivePromptBuilder.buildSystemPrompt(
            persona = CompanionPersona.BEST_FRIEND,
            expressiveVoice = true,
            customPersonaPrompt = "",
            language = SpokenLanguage.BILINGUAL
        )
        assertTrue(sysPrompt.contains("SRI LANKAN CASUAL SPOKEN SINHALA"))
    }
}
