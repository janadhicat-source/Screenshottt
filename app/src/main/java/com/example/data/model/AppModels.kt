package com.example.data.model

enum class LiveModelOption(
    val id: String,
    val displayName: String,
    val badge: String,
    val defaultVoice: String,
    val description: String
) {
    GEMINI_LIVE_1(
        id = "gemini-live-1",
        displayName = "Gemini Live 1",
        badge = "SINHALA+",
        defaultVoice = "Leda",
        description = "Direct free-tier Gemini Live 1 WebSocket with youthful cozy prosody, laughter & natural Sinhala."
    ),
    GEMINI_3_8_LIVE(
        id = "gemini-3.8-live",
        displayName = "Gemini 3.8 Live",
        badge = "FIREBASE",
        defaultVoice = "Leda",
        description = "Keyless Firebase AI Logic bidirectional Live model with youthful cozy voice, vision & barge-in."
    ),
    GEMINI_3_1_FLASH_LIVE(
        id = "gemini-3.1-flash-live-preview",
        displayName = "Gemini 3.1 Live",
        badge = "PREVIEW",
        defaultVoice = "Leda",
        description = "Direct Gemini Developer API preview Live model for real-time audio & Sinhala fallback."
    );

    val requiresDirectApiKey: Boolean
        get() = this == GEMINI_LIVE_1 || this == GEMINI_3_1_FLASH_LIVE

    companion object {
        fun fromId(id: String): LiveModelOption = when (id) {
            "gemini-live-1" -> GEMINI_LIVE_1
            "gemini-3.1-flash-live-preview" -> GEMINI_3_1_FLASH_LIVE
            "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-4-live",
            "gemini-3.5-flash-lite", "gemini-3.8-live" -> GEMINI_3_8_LIVE
            else -> GEMINI_3_8_LIVE
        }
    }
}

enum class SpokenLanguage(
    val label: String,
    val shortLabel: String,
    val code: String
) {
    SINHALA("Sinhala (සිංහල)", "සිංහල", "si"),
    BILINGUAL("Sinhala + English", "සිංහල+EN", "si-en"),
    ENGLISH("English", "English", "en")
}

enum class LiveVoiceOption(
    val voiceId: String,
    val subtitle: String
) {
    LEDA("Leda", "Youthful, cozy & teasing"),
    AOEDE("Aoede", "Warm & expressive"),
    ZEPHYR("Zephyr", "Soft & melodic"),
    PUCK("Puck", "Playful & witty"),
    KORE("Kore", "Bright & gentle"),
    CHARON("Charon", "Deep & steady");

    companion object {
        fun fromId(id: String?): LiveVoiceOption =
            entries.firstOrNull { it.voiceId.equals(id, ignoreCase = true) } ?: LEDA
    }
}

enum class SessionConnectionState(val label: String) {
    DISCONNECTED("Standby"),
    CONNECTING("Connecting…"),
    CONNECTED("Connected"),
    RECONNECTING("Reconnecting…"),
    ERROR("Attention")
}

enum class CaptureMode(val label: String, val shortLabel: String) {
    ON_DEMAND("On-Demand Snapshot", "Snapshot"),
    CONTINUOUS("Continuous Live Video", "Live Video")
}

enum class CaptureStatus(val label: String) {
    OFF("Off"),
    CAPTURING("Sharing"),
    PAUSED("Paused"),
    PRIVACY_SHIELD("Privacy Shield")
}

enum class MessageRole {
    USER,
    ASSISTANT,
    SYSTEM
}

enum class ThemeMode(val label: String) {
    DARK("Obsidian"),
    LIGHT("Daylight"),
    SYSTEM("System")
}

enum class CompanionPersona(
    val title: String,
    val shortLabel: String,
    val subtitle: String
) {
    ASSISTANT("Smart Assistant", "Assistant", "Helpful, crisp screen companion"),
    BEST_FRIEND("Best Friend", "Bestie", "Cozy, cheeky young-girl bestie · giggles & reacts"),
    COACH("Hype Coach", "Coach", "Upbeat, motivating & energetic"),
    CALM_COMPANION("Calm Listener", "Calm", "Gentle, soothing & empathetic"),
    CUSTOM("Custom Persona", "Custom", "Adapts to your requested role")
}

enum class ResponseLengthMode(
    val label: String,
    val shortLabel: String,
    val subtitle: String
) {
    LONG_IMMERSIVE(
        label = "Long & Immersive",
        shortLabel = "Long",
        subtitle = "Full, expressive multi-paragraph storytelling & deep replies"
    ),
    BALANCED(
        label = "Balanced Chat",
        shortLabel = "Balanced",
        subtitle = "Natural 3–5 beat conversational back-and-forth"
    ),
    CONCISE(
        label = "Quick & Crisp",
        shortLabel = "Quick",
        subtitle = "Short 1–3 sentence snappy replies"
    )
}

enum class EmotionMood(
    val label: String,
    val ttsPitch: Float,
    val ttsRateMultiplier: Float
) {
    NEUTRAL("Neutral", 1.0f, 0.98f),
    WARM("Warm", 1.02f, 0.96f),
    FLIRTY("Flirty", 1.03f, 0.93f),
    CLINGY("Clingy ♡", 1.02f, 0.94f),
    POUTY("Pouty", 0.97f, 0.92f),
    LAUGHING("Laughing", 1.05f, 1.02f),
    EMPATHETIC("Empathetic", 0.94f, 0.90f),
    EXCITED("Excited", 1.04f, 1.03f),
    SAD("Tender / Sad", 0.92f, 0.88f),
    CALM("Calm", 0.97f, 0.91f);

    companion object {
        fun fromTag(raw: String?): EmotionMood = when (raw?.trim()?.lowercase()) {
            "warm", "friendly", "affectionate" -> WARM
            "flirty", "teasing", "cheeky", "romantic", "smirk" -> FLIRTY
            "clingy", "miss_you", "attached", "needy", "sweet" -> CLINGY
            "pouty", "jealous", "sulky", "dramatic" -> POUTY
            "laughing", "laugh", "funny", "playful", "goofy" -> LAUGHING
            "empathetic", "comforting", "supportive" -> EMPATHETIC
            "excited", "hyped", "happy", "joyful" -> EXCITED
            "sad", "tender", "sorrowful" -> SAD
            "calm", "soothing", "gentle" -> CALM
            else -> NEUTRAL
        }
    }
}

enum class PointerShape {
    RING,
    ARROW,
    BOX;

    companion object {
        fun fromTag(raw: String?): PointerShape = when (raw?.trim()?.lowercase()) {
            "arrow", "pointer" -> ARROW
            "box", "rect", "area", "frame" -> BOX
            else -> RING
        }
    }
}

data class UiElementAnchor(
    val index: Int,
    val label: String,
    val leftPercent: Float,
    val topPercent: Float,
    val rightPercent: Float,
    val bottomPercent: Float,
    val centerXPercent: Float,
    val centerYPercent: Float,
    val clickable: Boolean = true,
    val scrollable: Boolean = false
) {
    fun containsPoint(xPct: Float, yPct: Float, marginPct: Float = 3.5f): Boolean =
        xPct in (leftPercent - marginPct)..(rightPercent + marginPct) &&
            yPct in (topPercent - marginPct)..(bottomPercent + marginPct)

    fun distanceTo(xPct: Float, yPct: Float): Float {
        val dx = centerXPercent - xPct
        val dy = centerYPercent - yPct
        return kotlin.math.sqrt(dx * dx + dy * dy)
    }
}

data class ScreenPointerTarget(
    val xPercent: Float,
    val yPercent: Float,
    val radiusPercent: Float = 8f,
    val leftPercent: Float? = null,
    val topPercent: Float? = null,
    val rightPercent: Float? = null,
    val bottomPercent: Float? = null,
    val anchorText: String = "",
    val snappedToBounds: Boolean = false,
    val shape: PointerShape = PointerShape.RING,
    val label: String = "",
    val stepInstruction: String = "",
    val stepNumber: Int = 1,
    val updatedAtMs: Long = System.currentTimeMillis()
) {
    val hasExplicitBounds: Boolean
        get() = leftPercent != null && topPercent != null && rightPercent != null && bottomPercent != null
}

enum class ActionTaskStatus(val label: String) {
    IDLE("Ready"),
    GUIDING("Guiding Live"),
    COMPLETED("Completed")
}

data class ActionStepLog(
    val stepNumber: Int,
    val instruction: String,
    val pointerLabel: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val completed: Boolean = false,
    val anchorText: String = "",
    val screenSignature: String = "",
    val repeatCount: Int = 1,
    val outcomeNote: String = ""
)

data class ActionGuideState(
    val isActionModeEnabled: Boolean = false,
    val status: ActionTaskStatus = ActionTaskStatus.IDLE,
    val goal: String = "",
    val currentInstruction: String = "",
    val activePointer: ScreenPointerTarget? = null,
    val stepCount: Int = 0,
    val checkIntervalSec: Int = 5,
    val nudgeIntervalSec: Int = 10,
    val secondsUntilNextCheck: Int = 5,
    val secondsUntilNextNudge: Int = 10,
    val screenChecksCount: Int = 0,
    val screenChangesCount: Int = 0,
    val voiceNudgesCount: Int = 0,
    val isPreviewActive: Boolean = false,
    val history: List<ActionStepLog> = emptyList(),
    val lastScreenSignature: String = "",
    val consecutiveSameScreenChecks: Int = 0,
    val lastCompletedTaskSummary: String = "",
    val visitedScreenSignatures: List<String> = emptyList()
)

data class FrameTelemetry(
    val captureStatus: CaptureStatus = CaptureStatus.OFF,
    val framesSent: Int = 0,
    val lastFrameBytes: Int = 0,
    val lastFrameWidth: Int = 0,
    val lastFrameHeight: Int = 0,
    val lastFrameTimestampMs: Long = 0L,
    val actualFps: Float = 0f,
    val totalBytesSent: Long = 0L
) {
    val lastFrameKb: String
        get() = if (lastFrameBytes > 0) "${(lastFrameBytes / 1024f).let { String.format("%.1f", it) }} KB" else "—"

    val totalMb: String
        get() = String.format("%.2f MB", totalBytesSent / (1024f * 1024f))
}

data class AppSettings(
    val primaryModel: LiveModelOption = LiveModelOption.GEMINI_3_8_LIVE,
    val fallbackModel: LiveModelOption = LiveModelOption.GEMINI_3_8_LIVE,
    val captureMode: CaptureMode = CaptureMode.ON_DEMAND,
    val scrollOverlapPercent: Int = 32,
    val hideOverlayDuringCapture: Boolean = true,
    val frameRateFps: Float = 1.0f,
    val jpegQuality: Int = 80,
    val maxFrameWidth: Int = 1080,
    val voiceOutputEnabled: Boolean = true,
    val isMuted: Boolean = false,
    val speechRate: Float = 0.97f,
    val privacyShieldActive: Boolean = false,
    val autoBubbleOnLeave: Boolean = true,
    val includeTranscripts: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val companionPersona: CompanionPersona = CompanionPersona.BEST_FRIEND,
    val expressiveVoiceEnabled: Boolean = true,
    val safetyBlockNone: Boolean = true,
    val customPersonaPrompt: String = "",
    val spokenLanguage: SpokenLanguage = SpokenLanguage.BILINGUAL,
    val live1Voice: LiveVoiceOption = LiveVoiceOption.LEDA,
    val geminiApiKey: String = "",
    val actionModeEnabled: Boolean = false,
    val actionCheckIntervalSec: Int = 5,
    val actionNudgeIntervalSec: Int = 10,
    val spotlightOverlayEnabled: Boolean = true,
    val visualGridEnabled: Boolean = true,
    val companionName: String = "Maya",
    val userNickname: String = "",
    val clingyFlirtyEnabled: Boolean = true,
    val proactiveReachOutEnabled: Boolean = true,
    val proactiveIntervalSec: Int = 30,
    val responseLengthMode: ResponseLengthMode = ResponseLengthMode.LONG_IMMERSIVE,
    val echoGuardEnabled: Boolean = true
)

enum class CompanionMemoryCategory(val label: String, val badge: String) {
    USER_FACT("About You", "FACT"),
    NICKNAME("Pet Name", "NAME"),
    INSIDE_JOKE("Inside Joke", "JOKE"),
    PREFERENCE("Your Vibe", "VIBE"),
    HER_THOUGHT("Her Thought", "MIND"),
    PROMISE("Promise", "PLAN");

    companion object {
        fun fromTag(raw: String?): CompanionMemoryCategory = when (raw?.trim()?.lowercase()) {
            "nickname", "pet_name", "name" -> NICKNAME
            "inside_joke", "joke", "funny" -> INSIDE_JOKE
            "preference", "like", "dislike", "vibe" -> PREFERENCE
            "her_thought", "thought", "daydream" -> HER_THOUGHT
            "promise", "plan" -> PROMISE
            else -> USER_FACT
        }
    }
}

data class CompanionMemory(
    val id: Long = 0L,
    val category: CompanionMemoryCategory = CompanionMemoryCategory.USER_FACT,
    val content: String,
    val importance: Int = 3,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastRecalledAtMs: Long = System.currentTimeMillis()
)

data class CompanionVibeState(
    val companionName: String = "Maya",
    val userNickname: String = "",
    val affectionLevel: Int = 64,
    val vibeTag: String = "Clingy & Playful",
    val innerThought: String = "Low-key waiting for you to pay attention to me ♡",
    val currentActivity: String = "Hanging out beside you",
    val proactiveCheckInsCount: Int = 0,
    val ignoredNudgesStreak: Int = 0,
    val lastInteractionAtMs: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: Long = 0L,
    val sessionId: Long = 0L,
    val role: MessageRole,
    val content: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val modelId: String = LiveModelOption.GEMINI_3_8_LIVE.id,
    val isPlaceholder: Boolean = false,
    val wasInterrupted: Boolean = false,
    val frameCountAtTurn: Int = 0
)

data class SessionSummary(
    val id: Long,
    val title: String,
    val modelId: String,
    val startedAtMs: Long,
    val endedAtMs: Long?,
    val messageCount: Int,
    val framesProcessed: Int,
    val resumeToken: String
)

data class LiveSessionSnapshot(
    val activeSessionId: Long? = null,
    val connectionState: SessionConnectionState = SessionConnectionState.DISCONNECTED,
    val activeModel: LiveModelOption = LiveModelOption.GEMINI_3_8_LIVE,
    val activePersona: CompanionPersona = CompanionPersona.BEST_FRIEND,
    val activeLanguage: SpokenLanguage = SpokenLanguage.BILINGUAL,
    val currentMood: EmotionMood = EmotionMood.WARM,
    val isUsingFallback: Boolean = false,
    val isGenerating: Boolean = false,
    val isSpeaking: Boolean = false,
    val isMicActive: Boolean = false,
    val isAutoReading: Boolean = false,
    val autoReadPageIndex: Int = 0,
    val autoReadStatus: String = "",
    val accessibilityConnected: Boolean = false,
    val resumeToken: String = "",
    val reconnectAttempts: Int = 0,
    val streamingDraft: String = "",
    val lastAssistantReply: String = "",
    val statusNotice: String? = null,
    val isPlaceholderBackend: Boolean = false,
    val overlayActive: Boolean = false,
    val frameTelemetry: FrameTelemetry = FrameTelemetry(),
    val actionGuide: ActionGuideState = ActionGuideState(),
    val companionVibe: CompanionVibeState = CompanionVibeState(),
    val memoriesCount: Int = 0,
    val messages: List<ChatMessage> = emptyList()
)

enum class SinhalaCategory(val label: String, val subtitle: String) {
    PRONOUNS_ADDRESS("Pronouns & Greetings", "Casual I/you/we & natural starters"),
    VERBS_CONJUGATION("Verbs & Endings", "Clean -නවා / -ලා / -න්න / -කෝ forms"),
    PARTICLES_SLANG("Particles & Slang", "නේ, අනේ, අප්පා, බං, කෝ, හරිද"),
    MODALS_HELPERS("Want, Can & Negative", "ඕනේ, එපා, පුළුවන්, බෑ, නෑ"),
    BESTIE_FLIRTY("Bestie & Flirty", "Real young Sri Lankan girl casual talk"),
    SCREEN_SINGLISH("Screen Singlish", "English app names + Sinhala grammar"),
    FIX_BROKEN_AI("Fix Broken AI", "Avoid stiff or cut-off AI phrasing"),
    LONG_FLOW("Long Chat Flow", "Multi-sentence natural Sri Lankan storytelling"),
    CUSTOM("My Phrases", "Custom Sinhala words you taught her")
}

data class SinhalaPhraseEntry(
    val id: String,
    val category: SinhalaCategory,
    val sinhala: String,
    val singlish: String,
    val englishMeaning: String,
    val pronunciationTip: String,
    val avoidBrokenForm: String = "",
    val customId: Long? = null
)
