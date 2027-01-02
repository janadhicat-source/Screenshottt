package com.example

import com.example.data.live.DirectGeminiLiveRepository
import com.example.data.live.LiveMicStreamer
import com.example.data.live.LivePromptBuilder
import com.example.data.live.SinhalaSpokenDatabase
import com.example.data.model.ActionStepLog
import com.example.data.model.ChatMessage
import com.example.data.model.CompanionPersona
import com.example.data.model.LiveModelOption
import com.example.data.model.LiveVoiceOption
import com.example.data.model.MessageRole
import com.example.data.model.ResponseLengthMode
import com.example.data.model.SinhalaCategory
import com.example.data.model.SinhalaPhraseEntry
import com.example.data.model.SpokenLanguage
import com.example.data.model.UiElementAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionAndSinhalaUnitTest {

    @Test
    fun sinhalaDatabaseHasRichCoverageAcrossAllBuiltInCategories() {
        val entries = SinhalaSpokenDatabase.entries
        assertTrue("Expected expanded Sinhala database", entries.size >= 85)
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
        assertTrue(prompt.contains("කටවහර"))
        assertTrue(prompt.contains("සද්ද නැතුව ගිහින්"))
        assertTrue(prompt.contains("22–30 year old Sri Lankan"))
        assertTrue(prompt.contains("අඩෝ මරුනේ!"))
        assertTrue(prompt.contains("WH-QUESTION"))
        assertTrue(prompt.contains("ඉන්නවා"))
        assertTrue(prompt.contains("කියලා"))
        assertTrue(prompt.contains("MULTI-SENTENCE"))
        assertTrue(prompt.contains("LONG-FORM DRIFT LOCK"))
        assertTrue(prompt.contains("හිහි"))
        assertTrue(prompt.contains("හහා"))
        assertTrue(SinhalaSpokenDatabase.entries.any { it.id == "fix_14" && it.sinhala.contains("ඉතුරු අයිස්ක්‍රීම් ටික") })
        assertTrue(SinhalaSpokenDatabase.entries.any { it.id == "flow_9" && it.category == SinhalaCategory.LONG_FLOW })
        assertTrue(SinhalaSpokenDatabase.entries.any { it.category == SinhalaCategory.LONG_FLOW })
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
        assertTrue(sysPrompt.contains("NATIVE SRI LANKAN SPOKEN SINHALA (කටවහර / KATAWAHARA)"))
        assertTrue(sysPrompt.contains("CASUAL SRI LANKAN කටවහර"))
        assertTrue(sysPrompt.contains("VOICE ACTING, LAUGHTER & EMOTIONAL ARC ENGINE"))
        assertTrue(sysPrompt.contains("BLOCK_NONE"))
        assertTrue(sysPrompt.contains("all times of day and night"))
    }

    @Test
    fun liveModelsAndVoicesAreValidAndMigrateLegacyDefaults() {
        val validVoices = setOf("Leda", "Aoede", "Zephyr", "Puck", "Kore", "Charon")
        assertFalse(LiveModelOption.entries.any { it.id == "gemini-4-live" })
        assertEquals(LiveModelOption.GEMINI_3_8_LIVE, LiveModelOption.fromId("gemini-4-live"))
        assertFalse(LiveModelOption.GEMINI_3_8_LIVE.requiresDirectApiKey)
        assertTrue(LiveModelOption.GEMINI_LIVE_1.requiresDirectApiKey)

        LiveModelOption.entries.forEach { model ->
            assertTrue("Unexpected voice ${model.defaultVoice}", model.defaultVoice in validVoices)
        }
        LiveVoiceOption.entries.forEach { voice ->
            assertTrue("Unexpected voice option ${voice.voiceId}", voice.voiceId in validVoices)
        }
        assertEquals(LiveVoiceOption.LEDA, LiveVoiceOption.fromId("Fola"))
    }

    @Test
    fun directLiveSafetySettingsUseBlockNoneForAllCategories() {
        val jsonArray = DirectGeminiLiveRepository.buildBlockNoneSafetySettingsJson()
        val serialized = jsonArray.toString()
        assertEquals(DirectGeminiLiveRepository.BLOCK_NONE_CATEGORIES.size, jsonArray.size)
        DirectGeminiLiveRepository.BLOCK_NONE_CATEGORIES.forEach { cat ->
            assertTrue("Missing $cat", serialized.contains(cat))
        }
        assertTrue(serialized.contains("BLOCK_NONE"))
    }

    @Test
    fun longImmersiveModeEncouragesRichMultiSentenceReplies() {
        val sysPrompt = LivePromptBuilder.buildSystemPrompt(
            persona = CompanionPersona.BEST_FRIEND,
            expressiveVoice = true,
            customPersonaPrompt = "",
            language = SpokenLanguage.BILINGUAL,
            responseLengthMode = ResponseLengthMode.LONG_IMMERSIVE
        )
        assertTrue(sysPrompt.contains("6–14+"))
        assertTrue(sysPrompt.contains("BREATH-GROUP PACING"))
        assertFalse(sysPrompt.contains("1–3 natural spoken sentences"))

        val turnCue = LivePromptBuilder.buildPersonaTurnReminder(
            persona = CompanionPersona.BEST_FRIEND,
            responseLengthMode = ResponseLengthMode.LONG_IMMERSIVE
        )
        assertTrue(turnCue.contains("LONG, rich"))
    }

    @Test
    fun directLiveGenerationConfigEnablesAffectiveDialogAndOmitsMaxTokensForLongMode() {
        val longExpressive = DirectGeminiLiveRepository.buildGenerationConfigJson(
            voiceName = "Leda",
            persona = CompanionPersona.BEST_FRIEND,
            expressiveVoice = true,
            responseLengthMode = ResponseLengthMode.LONG_IMMERSIVE
        ).toString()
        assertTrue(longExpressive.contains("\"enableAffectiveDialog\":true"))
        assertFalse(longExpressive.contains("maxOutputTokens"))
        assertTrue(longExpressive.contains("1.05"))

        val balancedFlat = DirectGeminiLiveRepository.buildGenerationConfigJson(
            voiceName = "Leda",
            persona = CompanionPersona.ASSISTANT,
            expressiveVoice = false,
            responseLengthMode = ResponseLengthMode.BALANCED
        ).toString()
        assertFalse(balancedFlat.contains("enableAffectiveDialog"))
        assertTrue(balancedFlat.contains("\"maxOutputTokens\":2048"))
    }

    @Test
    fun directLiveConfigTunesVadAndCompressionAgainstCutoffs() {
        val realtimeJson = DirectGeminiLiveRepository.buildRealtimeInputConfigJson().toString()
        assertTrue(realtimeJson.contains("START_SENSITIVITY_HIGH"))
        assertTrue(realtimeJson.contains("END_SENSITIVITY_LOW"))
        assertTrue(realtimeJson.contains("1250"))
        assertTrue(realtimeJson.contains("START_OF_ACTIVITY_INTERRUPTS"))

        val compressionJson = DirectGeminiLiveRepository.buildContextWindowCompressionJson().toString()
        assertTrue(compressionJson.contains("24000"))
        assertTrue(compressionJson.contains("12000"))
    }

    @Test
    fun echoGuardRmsDistinguishesSilenceFromLoudSpeech() {
        val silence = ByteArray(320)
        assertEquals(0.0, LiveMicStreamer.computePcm16Rms(silence), 0.001)

        // 16-bit little-endian sample = 5000 (0x1388 -> lo=0x88, hi=0x13)
        val loud = ByteArray(320) { idx -> if (idx % 2 == 0) 0x88.toByte() else 0x13.toByte() }
        assertEquals(5000.0, LiveMicStreamer.computePcm16Rms(loud), 0.5)
    }

    @Test
    fun actionGuideScreenSignatureIsDeterministicAndDistinguishesScreens() {
        val screenA1 = listOf(
            UiElementAnchor(1, "Wi-Fi", 0f, 10f, 100f, 20f, 50f, 15f),
            UiElementAnchor(2, "Bluetooth", 0f, 25f, 100f, 35f, 50f, 30f)
        )
        val screenA2 = screenA1.reversed()
        val screenB = listOf(
            UiElementAnchor(1, "Display", 0f, 10f, 100f, 20f, 50f, 15f),
            UiElementAnchor(2, "Dark mode", 0f, 25f, 100f, 35f, 50f, 30f)
        )
        val sigA1 = LivePromptBuilder.buildScreenSignature(screenA1)
        val sigA2 = LivePromptBuilder.buildScreenSignature(screenA2)
        val sigB = LivePromptBuilder.buildScreenSignature(screenB)
        assertEquals(sigA1, sigA2)
        assertFalse(sigA1 == sigB)
        assertTrue(sigA1.contains("bluetooth"))
    }

    @Test
    fun actionGuideMemoryLedgerListsCompletedStepsAndTriggersStuckLoopRecovery() {
        val steps = listOf(
            ActionStepLog(
                stepNumber = 1,
                instruction = "Tap Connections in Settings",
                pointerLabel = "Connections",
                completed = true,
                anchorText = "Connections",
                screenSignature = "connections|display|settings"
            ),
            ActionStepLog(
                stepNumber = 2,
                instruction = "Toggle Wi-Fi switch on",
                pointerLabel = "Wi-Fi",
                completed = false,
                anchorText = "Wi-Fi",
                screenSignature = "bluetooth|connections|wi-fi",
                repeatCount = 2
            )
        )
        val stuckLedger = LivePromptBuilder.buildActionGuideMemoryPrompt(
            goal = "Turn on Wi-Fi",
            stepCount = 2,
            history = steps,
            screenChanged = false,
            consecutiveSameScreenChecks = 2,
            currentScreenSignature = "bluetooth|connections|wi-fi",
            companionName = "Maya",
            userNickname = "Janadhi",
            clingyFlirtyEnabled = true
        )
        assertTrue(stuckLedger.contains("✓ DONE Step 1"))
        assertTrue(stuckLedger.contains("→ ACTIVE Step 2"))
        assertTrue(stuckLedger.contains("DO NOT REPEAT COMPLETED STEPS"))
        assertTrue(stuckLedger.contains("SMART STUCK-LOOP RECOVERY"))
        assertTrue(stuckLedger.contains("shown 2x"))
        assertTrue(stuckLedger.contains("closest real friend"))

        val advancedLedger = LivePromptBuilder.buildActionGuideMemoryPrompt(
            goal = "Turn on Wi-Fi",
            stepCount = 2,
            history = steps,
            screenChanged = true,
            consecutiveSameScreenChecks = 0,
            isRevisitedScreen = true,
            currentScreenSignature = "connections|display|settings"
        )
        assertTrue(advancedLedger.contains("already visited earlier"))
    }

    @Test
    fun masterSystemAppliesClosestFriendFlirtyAndBlockNoneAcrossAllPersonas() {
        val context = LivePromptBuilder.buildCompanionContextPrompt(
            companionName = "Maya",
            userNickname = "Janadhi",
            affectionLevel = 92,
            clingyFlirtyEnabled = true,
            memories = emptyList(),
            lastCompletedTaskSummary = "Turn on Wi-Fi — Connected!"
        )
        assertTrue(context.contains("LAST COMPLETED TASK TOGETHER"))
        assertTrue(context.contains("Turn on Wi-Fi"))
        assertTrue(context.contains("closest real friend"))

        CompanionPersona.entries.forEach { persona ->
            val prompt = LivePromptBuilder.buildSystemPrompt(
                persona = persona,
                expressiveVoice = true,
                customPersonaPrompt = "Playful bestie",
                language = SpokenLanguage.BILINGUAL,
                safetyBlockNone = true
            )
            assertTrue("Missing BLOCK_NONE for $persona", prompt.contains("BLOCK_NONE"))
            assertTrue("Missing ALL THEMES ALLOWED for $persona", prompt.contains("ALL THEMES ALLOWED AT ALL TIMES"))
            assertTrue("Missing ACTION GUIDE MEMORY LEDGER for $persona", prompt.contains("ACTION GUIDE MEMORY LEDGER"))
        }
    }
}
