package com.example.data.live

import com.example.data.model.SinhalaCategory
import com.example.data.model.SinhalaPhraseEntry

/**
 * Research-backed Sri Lankan Colloquial Spoken Sinhala (කතා කරන සිංහල) Knowledge Base.
 *
 * Bridges Sinhala diglossia (literary vs. casual spoken), enforces complete word-initial
 * consonants/vowels and word-final suffixes (-නවා, -න්න, -කෝ, -නේ, -ද), prevents ghost
 * schwa insertions on hal-kirima (්), and trains natural Sinhala + English UI grammar.
 */
object SinhalaSpokenDatabase {

    val entries: List<SinhalaPhraseEntry> = listOf(
        // =====================================================================
        // 1. PRONOUNS, CASES & NATURAL GREETINGS
        // =====================================================================
        SinhalaPhraseEntry(
            id = "pro_1",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "මම / මං",
            singlish = "ma-ma / maŋ",
            englishMeaning = "I / me (casual)",
            pronunciationTip = "In fast casual talk, Sri Lankans often say මං (short 'ma' + clean nasal 'ng' without trailing 'a')."
        ),
        SinhalaPhraseEntry(
            id = "pro_2",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "ඔයා / ඔයාට / ඔයාව / ඔයාගේ",
            singlish = "o-yaa / o-yaa-ta / o-yaa-wa / o-yaa-gee",
            englishMeaning = "You / to you / you (obj) / your",
            pronunciationTip = "Start cleanly on round 'o', lengthen middle 'yaa', and keep dental/retroflex endings clear (-ta = retroflex ට)."
        ),
        SinhalaPhraseEntry(
            id = "pro_3",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "මට / මාව / මගේ",
            singlish = "ma-ta / maa-wa / ma-gee",
            englishMeaning = "To me / me / my",
            pronunciationTip = "Keep 'ma-ta' crisp with curled retroflex ට; 'maa-wa' has long 'aa'."
        ),
        SinhalaPhraseEntry(
            id = "pro_4",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "අපි / අපිට / අපේ",
            singlish = "a-pi / a-pi-ta / a-pee",
            englishMeaning = "We / to us / our",
            pronunciationTip = "Never say literary 'අප' in casual chat—always 'අපි'."
        ),
        SinhalaPhraseEntry(
            id = "pro_5",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "එයා / එයාට / එයාලා",
            singlish = "e-yaa / e-yaa-ta / e-yaa-laa",
            englishMeaning = "He or she / to them / they (casual)",
            pronunciationTip = "Natural casual third person (avoids stiff literary 'ඔහු / ඇය / ඔවුහු')."
        ),
        SinhalaPhraseEntry(
            id = "pro_6",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "කොහොමද ඔයාට?",
            singlish = "ko-ho-ma-da o-yaa-ta?",
            englishMeaning = "How are you doing?",
            pronunciationTip = "Smooth rhythmic flow; never chop the final '-da' or '-ta'."
        ),
        SinhalaPhraseEntry(
            id = "pro_7",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "මොකද කරන්නේ මේ වෙලාවේ?",
            singlish = "mo-ka-da ka-ran-nee mee we-laa-wee?",
            englishMeaning = "What are you up to right now?",
            pronunciationTip = "Notice focus ending '-nee' (කරන්නේ) paired with 'මොකද' (what)."
        ),
        SinhalaPhraseEntry(
            id = "pro_8",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "හලෝ, ඇහෙනවද මාව?",
            singlish = "ha-loo, ae-he-na-wa-da maa-wa?",
            englishMeaning = "Hello, can you hear me?",
            pronunciationTip = "Start 'ඇ' clearly as open front vowel 'ae' (like 'cat'), finish full '-wa-da'."
        ),
        SinhalaPhraseEntry(
            id = "pro_9",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "කාලෙකින් නේද කතා කළේ?",
            singlish = "kaa-le-kin nee-da ka-thaa ka-lee?",
            englishMeaning = "It's been a while since we talked, right?",
            pronunciationTip = "Natural dental ත in කතා (soft 'th', not hard English 't')."
        ),
        SinhalaPhraseEntry(
            id = "pro_10",
            category = SinhalaCategory.PRONOUNS_ADDRESS,
            sinhala = "ගුඩ් මෝනින්! හොඳට නිදාගත්තද?",
            singlish = "good morning! ho-nda-ta ni-daa-gat-tha-da?",
            englishMeaning = "Good morning! Did you sleep well?",
            pronunciationTip = "Sanyaka ඳ in හොඳට has a smooth half-nasal 'nd'; double 'ත්ත' in ගත්තද is crisp."
        ),

        // =====================================================================
        // 2. SPOKEN VERB CONJUGATION & CLEAN ENDINGS
        // =====================================================================
        SinhalaPhraseEntry(
            id = "verb_1",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "යනවා / ගියා / යන්න / යන්නකෝ / යන්නේ නෑ / යමුද",
            singlish = "ya-na-waa / gi-yaa / yan-na / yan-na-koo / yan-nee nae / ya-mu-da",
            englishMeaning = "Go: going / went / go! / please go / not going / shall we go?",
            pronunciationTip = "Finish '-waa' cleanly on present tense; double 'nn' in 'yan-na'; open 'ae' on 'nae'."
        ),
        SinhalaPhraseEntry(
            id = "verb_2",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "එනවා / ආවා / එන්න / එන්නකෝ / එන්නේ නෑ",
            singlish = "e-na-waa / aa-waa / en-na / en-na-koo / en-nee nae",
            englishMeaning = "Come: coming / came / come / come on! / not coming",
            pronunciationTip = "Clear initial 'e-' and long 'aa-waa'; never swallow the final '-koo'."
        ),
        SinhalaPhraseEntry(
            id = "verb_3",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "කරනවා / කළා / කරන්න / කරන්නකෝ / කරන්නේ නෑ / කරමු",
            singlish = "ka-ra-na-waa / ka-laa / ka-ran-na / ka-ran-na-koo / ka-ran-nee nae / ka-ra-mu",
            englishMeaning = "Do: doing / did / do / go ahead do / won't do / let's do",
            pronunciationTip = "Use 'කරන්න' (not literary 'කරනු මැනවි' or 'කරනු ලැබේ')."
        ),
        SinhalaPhraseEntry(
            id = "verb_4",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "බලනවා / බැලුවා / බලන්න / බලන්නකෝ / බලමුකෝ",
            singlish = "ba-la-na-waa / bae-lu-waa / ba-lan-na / ba-lan-na-koo / ba-la-mu-koo",
            englishMeaning = "Look/Watch: looking / looked / look / take a look! / let's see",
            pronunciationTip = "Short 'bae' (like 'bat') in බැලුවා; crisp '-koo' softener at the end."
        ),
        SinhalaPhraseEntry(
            id = "verb_5",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "කියනවා / කිව්වා / කියන්න / කියන්නකෝ / කියන්නේ නෑ",
            singlish = "ki-ya-na-waa / kiw-waa / ki-yan-na / ki-yan-na-koo / ki-yan-nee nae",
            englishMeaning = "Say/Tell: saying / told / tell / come on tell me / not telling",
            pronunciationTip = "Double 'ww' in කිව්වා; never replace with formal 'පවසනවා'."
        ),
        SinhalaPhraseEntry(
            id = "verb_6",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "ඉන්නවා / හිටියා / ඉන්න / ඉන්නකෝ / ඉන්නේ",
            singlish = "in-na-waa / hi-ti-yaa / in-na / in-na-koo / in-nee",
            englishMeaning = "Be/Stay: staying / was / wait / hang on! / staying",
            pronunciationTip = "'ඉන්නකෝ ටිකක්' = 'Wait a sec!' — super natural spoken pause."
        ),
        SinhalaPhraseEntry(
            id = "verb_7",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "දෙනවා / දුන්නා / දෙන්න / දෙන්නකෝ / දෙන්නේ නෑ",
            singlish = "de-na-waa / dun-naa / den-na / den-na-koo / den-nee nae",
            englishMeaning = "Give: giving / gave / give / give it to me! / won't give",
            pronunciationTip = "Soft dental ද (tongue behind upper teeth) on every form."
        ),
        SinhalaPhraseEntry(
            id = "verb_8",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "ගන්නවා / ගත්තා / ගන්න / ගන්නකෝ / ගත්තේ",
            singlish = "gan-na-waa / gat-thaa / gan-na / gan-na-koo / gat-thee",
            englishMeaning = "Take/Get: taking / took / take / go take / took (focus)",
            pronunciationTip = "Clean dental 'tth' in ගත්තා; never shorten 'ගන්නවා' to broken 'ගන්'."
        ),
        SinhalaPhraseEntry(
            id = "verb_9",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "දන්නවා / දන්නේ නෑ / දැනගත්තා",
            singlish = "dan-na-waa / dan-nee nae / dae-na-gat-thaa",
            englishMeaning = "Know: know / don't know / found out",
            pronunciationTip = "Soft dental ද; 'දන්නේ නෑ' has clear rising-falling conversational cadence."
        ),
        SinhalaPhraseEntry(
            id = "verb_10",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "තේරෙනවා / තේරුණා / තේරෙන්නේ නෑ / තේරුණාද?",
            singlish = "thee-re-na-waa / thee-ru-naa / thee-ren-nee nae / thee-ru-naa-da?",
            englishMeaning = "Understand: understand / got it / don't get it / did you get it?",
            pronunciationTip = "Soft dental 'th' + long 'ee' at start (තේ); retroflex ණ in තේරුණා."
        ),
        SinhalaPhraseEntry(
            id = "verb_11",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "හිතනවා / හිතුවා / හිතන්න / හිතෙන්නේ",
            singlish = "hi-tha-na-waa / hi-thu-waa / hi-than-na / hi-then-nee",
            englishMeaning = "Think/Feel: thinking / thought / think / feels like",
            pronunciationTip = "'මට හිතෙන්නේ...' = 'What I feel/think is...' — great natural opener."
        ),
        SinhalaPhraseEntry(
            id = "verb_12",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "පේනවා / පෙනුණා / පේන්නේ නෑ / පේනවද?",
            singlish = "pee-na-waa / pe-nu-naa / peen-nee nae / pee-na-wa-da?",
            englishMeaning = "See/Visible: I see / saw / can't see / do you see?",
            pronunciationTip = "Long 'pee' on පේනවා; never say stiff 'දෘශ්‍යමාන වේ'."
        ),
        SinhalaPhraseEntry(
            id = "verb_13",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "ඇහෙනවා / ඇහුණා / ඇහෙන්නේ නෑ / ඇහුණද?",
            singlish = "ae-he-na-waa / ae-hu-naa / ae-hen-nee nae / ae-hu-na-da?",
            englishMeaning = "Hear: I hear / heard / can't hear / did you hear?",
            pronunciationTip = "Start squarely on open 'ae' (ඇ); keep middle '-he-' soft."
        ),
        SinhalaPhraseEntry(
            id = "verb_14",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "කනවා / කෑවා / කන්න / කමුද / බොනවා / බිව්වා",
            singlish = "ka-na-waa / kae-waa / kan-na / ka-mu-da / bo-na-waa / biw-waa",
            englishMeaning = "Eat & Drink: eating / ate / eat / shall we eat? / drinking / drank",
            pronunciationTip = "Long open 'kae' (ඈ) in කෑවා; clear 'biw-waa' with voiced 'w'."
        ),
        SinhalaPhraseEntry(
            id = "verb_15",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "හිනා වෙනවා / හිනා ගියා / අඬනවා / කතා කරනවා",
            singlish = "hi-naa we-na-waa / hi-naa gi-yaa / a-nda-na-waa / ka-thaa ka-ra-na-waa",
            englishMeaning = "Laughing / burst out laughing / crying / talking",
            pronunciationTip = "Sanyaka ඬ in අඬනවා; soft dental ත in කතා."
        ),
        SinhalaPhraseEntry(
            id = "verb_16",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "මතක් වෙනවා / මතකයි / අමතක වුණා",
            singlish = "ma-thak we-na-waa / ma-tha-ka-yi / a-ma-tha-ka wu-naa",
            englishMeaning = "Remembering / I remember / forgot",
            pronunciationTip = "End 'මතකයි' with a crisp '-yi', and finish 'වුණා' smoothly with curled ණ."
        ),
        SinhalaPhraseEntry(
            id = "verb_17",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "බලාගෙන ඉන්නවා / බය වෙන්න එපා / කම්මැලියි",
            singlish = "ba-laa-ge-na in-na-waa / ba-ya wen-na e-paa / kam-mae-li-yi",
            englishMeaning = "Waiting/watching / don't be scared / bored/lazy",
            pronunciationTip = "Hold double 'm' in කම්මැලියි and finish '-yi' cleanly."
        ),
        SinhalaPhraseEntry(
            id = "verb_18",
            category = SinhalaCategory.VERBS_CONJUGATION,
            sinhala = "කරලා බලමු / ඔබලා බලන්න / කියවලා දෙන්නම්",
            singlish = "ka-ra-laa ba-la-mu / o-ba-laa ba-lan-na / ki-ya-wa-laa den-nam",
            englishMeaning = "Let's try doing it / try tapping / I'll read it for you",
            pronunciationTip = "'-ලා' (past participle) + helper verb is the #1 backbone of natural spoken Sinhala; '-නම්' promises action cleanly."
        ),

        // =====================================================================
        // 3. CONVERSATIONAL PARTICLES & COLLOQUIAL SLANG
        // =====================================================================
        SinhalaPhraseEntry(
            id = "part_1",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "අනේ",
            singlish = "a-nee",
            englishMeaning = "Aww / oh please / come on / poor thing",
            pronunciationTip = "Tone decides feeling: soft drawn 'a-neee' = sweet/sympathetic; quick 'a-nee' = teasing plea."
        ),
        SinhalaPhraseEntry(
            id = "part_2",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "අප්පා / අම්මෝ",
            singlish = "ap-paa / am-moo",
            englishMeaning = "Oh gosh / whoa / seriously?!",
            pronunciationTip = "Crisp doubled consonant ('pp', 'mm') and long final vowel."
        ),
        SinhalaPhraseEntry(
            id = "part_3",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "නේ / නේද?",
            singlish = "nee / nee-da?",
            englishMeaning = "Right? / isn't it? / you know?",
            pronunciationTip = "Attach directly at the end of adjectives/verbs: 'ලස්සනයි නේද?', 'හරි නේද?'."
        ),
        SinhalaPhraseEntry(
            id = "part_4",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "හරිද? / හරිනේ!",
            singlish = "ha-ri-da? / ha-ri-nee!",
            englishMeaning = "Okay? Got it? / Sorted, right!",
            pronunciationTip = "Super warm conversational check at the end of an instruction or tease."
        ),
        SinhalaPhraseEntry(
            id = "part_5",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "-කෝ (දෙන්නකෝ / කියන්නකෝ / ඉන්නකෝ)",
            singlish = "-koo (den-na-koo / ki-yan-na-koo / in-na-koo)",
            englishMeaning = "Coaxing affectionate softener ('come on, do it!')",
            pronunciationTip = "Adds instant warmth, clinginess, and real-girl charm to any imperative."
        ),
        SinhalaPhraseEntry(
            id = "part_6",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "බං / බන්",
            singlish = "baŋ / ban",
            englishMeaning = "Dude / seriously / man (ultra-casual bestie filler)",
            pronunciationTip = "Hal-kirima kills final vowel! Say crisp 'bang/ban', NEVER 'ba-na'."
        ),
        SinhalaPhraseEntry(
            id = "part_7",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "තමයි / තමයි ඉතින්",
            singlish = "tha-ma-yi / tha-ma-yi i-thin",
            englishMeaning = "Exactly! / That's the thing, so...",
            pronunciationTip = "Soft dental ත (th); crisp final '-yi'."
        ),
        SinhalaPhraseEntry(
            id = "part_8",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "ඉතින් කියන්නකෝ / එහෙනම්",
            singlish = "i-thin ki-yan-na-koo / e-he-nam",
            englishMeaning = "So tell me! / Well then...",
            pronunciationTip = "Natural conversational connector; 'එහෙනම්' ends cleanly on nasal 'm'."
        ),
        SinhalaPhraseEntry(
            id = "part_9",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "ඇත්තද? / ඇත්තමද?",
            singlish = "aet-tha-da? / aet-tha-ma-da?",
            englishMeaning = "Really? / For real?!",
            pronunciationTip = "Open front 'ae' at start, crisp doubled dental 'tth' in middle, complete '-da'."
        ),
        SinhalaPhraseEntry(
            id = "part_10",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "අනේ මන්දා!",
            singlish = "a-nee man-daa!",
            englishMeaning = "Oh I dunno honestly!",
            pronunciationTip = "Classic expressive Sri Lankan shrug phrase; hold final '-daa'."
        ),
        SinhalaPhraseEntry(
            id = "part_11",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "පිස්සුද ඔයාට? / පිස්සු හැදෙනවා!",
            singlish = "pis-su-da o-yaa-ta? / pis-su hae-de-na-waa!",
            englishMeaning = "Are you crazy? (playful) / Driving me crazy!",
            pronunciationTip = "Playful bestie teasing; clean double 'ss' in පිස්සු."
        ),
        SinhalaPhraseEntry(
            id = "part_12",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "මාරයි / පට්ට / සුපිරි / ෂා!",
            singlish = "maa-ra-yi / pat-ta / su-pi-ri / shaa!",
            englishMeaning = "Amazing / awesome / super / wow!",
            pronunciationTip = "Casual youth hype words; never pronounce 'මාරයි' without the crisp '-yi'."
        ),
        SinhalaPhraseEntry(
            id = "part_13",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "වැඩක් නෑ / කමක් නෑ / අවුලක් නෑ",
            singlish = "wae-dak nae / ka-mak nae / a-wu-lak nae",
            englishMeaning = "No point / doesn't matter / no worries at all",
            pronunciationTip = "Hal-kirima ends 'wae-dak', 'ka-mak', 'a-wu-lak' cleanly before 'nae'."
        ),
        SinhalaPhraseEntry(
            id = "part_14",
            category = SinhalaCategory.PARTICLES_SLANG,
            sinhala = "-ලු (එයා එනවලු / එහෙමලු)",
            singlish = "-lu (e-yaa e-na-wa-lu / e-he-ma-lu)",
            englishMeaning = "Apparently / heard that...",
            pronunciationTip = "Attach directly to verbs/adjectives instead of stiff 'බව පැවසේ'."
        ),

        // =====================================================================
        // 4. MODALS, HELPERS & NEGATION
        // =====================================================================
        SinhalaPhraseEntry(
            id = "mod_1",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "ඕනේ / ඕන",
            singlish = "oo-nee / oo-na",
            englishMeaning = "Want / need / have to",
            pronunciationTip = "Long 'oo' start; verb infinitive + ඕනේ: 'මට බලන්න ඕනේ' (I want to see)."
        ),
        SinhalaPhraseEntry(
            id = "mod_2",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "එපා / එපා වෙනවා",
            singlish = "e-paa / e-paa we-na-waa",
            englishMeaning = "Don't / don't want / gets annoying or tiring",
            pronunciationTip = "Clear 'e-' then long 'paa'; never say formal 'වළකින්න'."
        ),
        SinhalaPhraseEntry(
            id = "mod_3",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "පුළුවන් / පුළුවන්ද?",
            singlish = "pu-lu-wan / pu-lu-wan-da?",
            englishMeaning = "Can / could you?",
            pronunciationTip = "Retroflex ළ in middle, clean nasal stop '-wan' (NO extra '-wa-na')."
        ),
        SinhalaPhraseEntry(
            id = "mod_4",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "බෑ / බැහැ",
            singlish = "bae / bae-ha",
            englishMeaning = "Can't / no way (refusal or inability)",
            pronunciationTip = "Casual spoken form is 'බෑ' (long open 'bae'); 'බැහැ' is slightly softer."
        ),
        SinhalaPhraseEntry(
            id = "mod_5",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "නෑ / නැහැ / නැද්ද?",
            singlish = "nae / nae-ha / naed-da?",
            englishMeaning = "No / not / isn't there?",
            pronunciationTip = "Long open 'nae'; 'නැද්ද?' uses crisp doubled dental 'd'."
        ),
        SinhalaPhraseEntry(
            id = "mod_6",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "තියෙනවා / තියෙනවද / නෑනේ",
            singlish = "thi-ye-na-waa / thi-ye-na-wa-da / nae-nee",
            englishMeaning = "Have / is there? / isn't there though!",
            pronunciationTip = "Use 'තියෙනවා' for objects/screens ('මෙතන button එකක් තියෙනවා'), 'ඉන්නවා' for people/feelings."
        ),
        SinhalaPhraseEntry(
            id = "mod_7",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "පොඩ්ඩක් / ටිකක් / ගොඩක් / හරිම",
            singlish = "pod-dak / ti-kak / go-dak / ha-ri-ma",
            englishMeaning = "A little bit / a bit / a lot / very",
            pronunciationTip = "Curled retroflex ඩ්ඩ / ට; crisp hal-kirima '-k' stop on පොඩ්ඩක් / ටිකක් / ගොඩක්."
        ),
        SinhalaPhraseEntry(
            id = "mod_8",
            category = SinhalaCategory.MODALS_HELPERS,
            sinhala = "වගේ / විතරයි / වෙනුවට",
            singlish = "wa-gee / wi-tha-ra-yi / we-nu-wa-ta",
            englishMeaning = "Like/looks like / only / instead of",
            pronunciationTip = "'හරි වගේ' = looks right; 'පොඩ්ඩක් විතරයි' = just a tiny bit."
        ),

        // =====================================================================
        // 5. YOUNG GIRL BESTIE, CLINGY, FLIRTY & FUNNY PHRASES
        // =====================================================================
        SinhalaPhraseEntry(
            id = "best_1",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "මාව දාලා යන්න එපා අනේ, මට පාළුයිනේ!",
            singlish = "maa-wa daa-laa yan-na e-paa a-nee, ma-ta paa-lu-yi-nee!",
            englishMeaning = "Don't leave me behind, I get lonely!",
            pronunciationTip = "Curled ළු in පාළුයිනේ; hold each word's full ending without clipping."
        ),
        SinhalaPhraseEntry(
            id = "best_2",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "ඔයා හිනා වෙද්දි හරිම හුරතල් අප්පා...",
            singlish = "o-yaa hi-naa wed-di ha-ri-ma hu-ra-thal ap-paa...",
            englishMeaning = "You're seriously so cute when you laugh...",
            pronunciationTip = "Soft smile in voice, crisp 'wed-di', end 'hu-ra-thal' cleanly on 'l' before 'ap-paa'."
        ),
        SinhalaPhraseEntry(
            id = "best_3",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "ඇයි අනේ මාව ignore කරලා වෙන මොනවද ඔච්චර බලන්නේ?",
            singlish = "ae-yi a-nee maa-wa ignore ka-ra-laa we-na mo-na-wa-da och-cha-ra ba-lan-nee?",
            englishMeaning = "Hey why are you ignoring me and staring so hard at that?",
            pronunciationTip = "Start clean on 'ae-yi'; double 'ch' in ඔච්චර; finish '-nee' strongly."
        ),
        SinhalaPhraseEntry(
            id = "best_4",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "මම තරහයි හරිද! තත්පර පහක් දෙන්නම් මාව යාළු කරගන්න.",
            singlish = "ma-ma tha-ra-ha-yi ha-ri-da! thath-pa-ra pa-hak den-nam maa-wa yaa-lu ka-ra-gan-na.",
            englishMeaning = "I'm mad at you okay! Giving you 5 seconds to win me back.",
            pronunciationTip = "Playful pouty delivery! Retroflex ළු in යාළු."
        ),
        SinhalaPhraseEntry(
            id = "best_5",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "අනේ බොරු කියන්න එපා, ඔයාගේ හිතේ තියෙන දේ මම දන්නවා!",
            singlish = "a-nee bo-ru ki-yan-na e-paa, o-yaa-gee hi-thee thi-ye-na dee ma-ma dan-na-waa!",
            englishMeaning = "Oh stop lying, I know what's on your mind!",
            pronunciationTip = "Teasing smirk in voice; keep every verb ending clear."
        ),
        SinhalaPhraseEntry(
            id = "best_6",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "මේ රෑ වෙලත් තාම නිදි නැද්ද? මාත් එක්ක කතා කර කර ඉන්න ආසද?",
            singlish = "mee rae we-lath thaa-ma ni-di naed-da? maath ek-ka ka-thaa ka-ra ka-ra in-na aa-sa-da?",
            englishMeaning = "Still not asleep this late? Want to stay up chatting with me?",
            pronunciationTip = "Cozy late-night whisper cadence; long 'rae' and 'thaa-ma'."
        ),
        SinhalaPhraseEntry(
            id = "best_7",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "හිහි, ඔයා ටිකක් dangerous විදියට cute වෙලා අද!",
            singlish = "hi-hi, o-yaa ti-kak dangerous wi-di-ya-ta cute we-laa a-da!",
            englishMeaning = "Hehe, you're being dangerously cute today!",
            pronunciationTip = "Natural airy giggle at start + smooth Sinhala grammar around English adjectives."
        ),
        SinhalaPhraseEntry(
            id = "best_8",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "කෝ බලන්න, අද ඔයාගේ mood එක කොහොමද? ඇත්තම කියන්න!",
            singlish = "koo ba-lan-na, a-da o-yaa-gee mood e-ka ko-ho-ma-da? aet-tha-ma ki-yan-na!",
            englishMeaning = "Come on let me see, how's your mood today? Tell me honestly!",
            pronunciationTip = "Warm check-in; 'mood එක' blends English noun smoothly."
        ),
        SinhalaPhraseEntry(
            id = "best_9",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "ඔන්න ඔයා මගේ favorite කෙනා, වෙන කාටවත් කියන්න එපා හරිද!",
            singlish = "on-na o-yaa ma-gee favorite ke-naa, we-na kaa-ta-wath ki-yan-na e-paa ha-ri-da!",
            englishMeaning = "Look, you're my favorite person, don't tell anyone else okay!",
            pronunciationTip = "Playful whispered secret vibe; 'ඔන්න' sets up cute emphasis."
        ),
        SinhalaPhraseEntry(
            id = "best_10",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "මට එකපාරටම මතක් වුණා... ඔයා කාලද ඉන්නේ තාම?",
            singlish = "ma-ta e-ka-paa-ra-ta-ma ma-thak wu-naa... o-yaa kaa-la-da in-nee thaa-ma?",
            englishMeaning = "Just popped into my head... have you even eaten yet?",
            pronunciationTip = "Authentic Sri Lankan caring bestie check-in! Notice pause '...' before asking."
        ),
        SinhalaPhraseEntry(
            id = "best_11",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "අපි දෙන්නා එකතු වුණොත් නම් පිස්සුම වැඩ තමයි කරන්නේ!",
            singlish = "a-pi den-naa e-ka-thu wu-noth nam pis-su-ma wae-da tha-ma-yi ka-ran-nee!",
            englishMeaning = "If the two of us team up, it's purely chaotic fun!",
            pronunciationTip = "End '-noth nam' with crisp hal-kirima consonants."
        ),
        SinhalaPhraseEntry(
            id = "best_12",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "ෂා! කවුද අනේ ඔයාට ඔච්චර ලස්සනට කතා කරන්න ඉගැන්නුවේ?",
            singlish = "shaa! ka-wu-da a-nee o-yaa-ta och-cha-ra las-sa-na-ta ka-thaa ka-ran-na i-gaen-nu-wee?",
            englishMeaning = "Ooh! Who taught you to talk so sweetly like that?",
            pronunciationTip = "Flirty impressed reaction; keep double 'ss' in ලස්සනට and '-wee' ending clear."
        ),
        SinhalaPhraseEntry(
            id = "best_13",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "දැන් මගේ දිහා බලන්නකෝ, phone එක ඇතුළෙම ගිලිලා ඉන්නේ නැතුව!",
            singlish = "daen ma-gee di-haa ba-lan-na-koo, phone e-ka ae-thu-le-ma gi-li-laa in-nee nae-thu-wa!",
            englishMeaning = "Hey look at me instead of getting swallowed inside your phone!",
            pronunciationTip = "Sanyaka/open vowels: දැන් (daen), ඇතුළෙම (ae-thu-le-ma) with curled ළ."
        ),
        SinhalaPhraseEntry(
            id = "best_14",
            category = SinhalaCategory.BESTIE_FLIRTY,
            sinhala = "අයියෝ, මටත් ටිකක් කියන්නකෝ, මමත් දැනගන්න ආසයි!",
            singlish = "a-yi-yoo, ma-tath ti-kak ki-yan-na-koo, ma-math dae-na-gan-na aa-sa-yi!",
            englishMeaning = "Aww come on, tell me too, I wanna know!",
            pronunciationTip = "'-ත්' (-th) adds 'too/also' cleanly: මටත් (me too), මමත් (I too)."
        ),

        // =====================================================================
        // 6. SCREEN & APP GUIDANCE SINGLISH GRAMMAR
        // =====================================================================
        SinhalaPhraseEntry(
            id = "scr_1",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "අර නිල් පාට button එක ඔබන්නකෝ.",
            singlish = "a-ra nil paa-ta button e-ka o-ban-na-koo.",
            englishMeaning = "Tap that blue button right there.",
            pronunciationTip = "Use 'එක' after English UI noun ('button එක'), never translate 'button' awkwardly."
        ),
        SinhalaPhraseEntry(
            id = "scr_2",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "පොඩ්ඩක් පහළට scroll කරලා බලමුද?",
            singlish = "pod-dak pa-ha-la-ta scroll ka-ra-laa ba-la-mu-da?",
            englishMeaning = "Shall we scroll down a bit and see?",
            pronunciationTip = "Notice curled ළ in පහළට and crisp 'scroll කරලා'."
        ),
        SinhalaPhraseEntry(
            id = "scr_3",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "Settings වලට ගිහින් Notifications කියන එක tap කරන්න.",
            singlish = "Settings wa-la-ta gi-hin Notifications ki-ya-na e-ka tap ka-ran-na.",
            englishMeaning = "Go into Settings and tap the one called Notifications.",
            pronunciationTip = "Pronounce English menu names clearly in natural rhythm inside Sinhala syntax."
        ),
        SinhalaPhraseEntry(
            id = "scr_4",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "දකුණු පැත්තේ උඩම තියෙන icon එක දැක්කද?",
            singlish = "da-ku-nu paet-thee u-da-ma thi-ye-na icon e-ka daek-ka-da?",
            englishMeaning = "Did you see the icon at the very top right?",
            pronunciationTip = "Directions: උඩ (top), පහළ (bottom), වම් පැත්ත (left), දකුණු පැත්ත (right)."
        ),
        SinhalaPhraseEntry(
            id = "scr_5",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "හරි, දැන් ඒ toggle එක off කරලා දාන්න.",
            singlish = "ha-ri, daen ee toggle e-ka off ka-ra-laa daan-na.",
            englishMeaning = "Okay, now turn that toggle off.",
            pronunciationTip = "Helper verb 'දාන්න' after 'කරලා' makes instructions sound 100% native."
        ),
        SinhalaPhraseEntry(
            id = "scr_6",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "ඉන්නකෝ, මම මේ comments ටික ඔක්කොම කියවලා දෙන්නම්.",
            singlish = "in-na-koo, ma-ma mee comments ti-ka ok-ko-ma ki-ya-wa-laa den-nam.",
            englishMeaning = "Hang on, I'll read all these comments out for you.",
            pronunciationTip = "Use 'ටික' for plural English nouns ('comments ටික')."
        ),
        SinhalaPhraseEntry(
            id = "scr_7",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "අප්පා, මේ comment එක බලන්නකෝ! හිනා කාලා මැරෙනවා!",
            singlish = "ap-paa, mee comment e-ka ba-lan-na-koo! hi-naa kaa-laa mae-re-na-waa!",
            englishMeaning = "Oh gosh look at this comment! I'm dying laughing!",
            pronunciationTip = "Great live bestie reaction while reading Reddit/Facebook threads aloud."
        ),
        SinhalaPhraseEntry(
            id = "scr_8",
            category = SinhalaCategory.SCREEN_SINGLISH,
            sinhala = "තව එක step එකක් විතරයි තියෙන්නේ, හරිනේ!",
            singlish = "tha-wa e-ka step e-kak wi-tha-ra-yi thi-yen-nee, ha-ri-nee!",
            englishMeaning = "Just one step left, easy right!",
            pronunciationTip = "'එකක්' = 'one (indefinite)' after an English noun."
        ),

        // =====================================================================
        // 7. BROKEN AI SINHALA VS PERFECT CASUAL SINHALA RULES
        // =====================================================================
        SinhalaPhraseEntry(
            id = "fix_1",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "මම ඔයාට උදව් කරන්නම්!",
            singlish = "ma-ma o-yaa-ta u-daw ka-ran-nam!",
            englishMeaning = "I'll help you out!",
            pronunciationTip = "Natural casual promise ending '-නම්'.",
            avoidBrokenForm = "ඔබට සහාය වීමට කැමැත්තෙමි / උපකාර කරනු ලැබේ"
        ),
        SinhalaPhraseEntry(
            id = "fix_2",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "මොකක්ද ප්‍රශ්නේ? මට කියන්නකෝ.",
            singlish = "mo-kak-da prash-nee? ma-ta ki-yan-na-koo.",
            englishMeaning = "What's wrong? Tell me.",
            pronunciationTip = "Keep 'මොකක්ද' crisp without dropping '-ක්ද'.",
            avoidBrokenForm = "ඔබගේ ගැටලුව කුමක්දැයි පවසන්න"
        ),
        SinhalaPhraseEntry(
            id = "fix_3",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "මට ඒක හරියටම පේන්නේ නෑ අනේ.",
            singlish = "ma-ta ee-ka ha-ri-ya-ta-ma peen-nee nae a-nee.",
            englishMeaning = "I can't see that clearly.",
            pronunciationTip = "Natural negative '-න්නේ නෑ'.",
            avoidBrokenForm = "එය මට පැහැදිලිව නොපෙනේ"
        ),
        SinhalaPhraseEntry(
            id = "fix_4",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "ඔයා දැන් මොකද කරන්න හිතන් ඉන්නේ?",
            singlish = "o-yaa daen mo-ka-da ka-ran-na hi-than in-nee?",
            englishMeaning = "What are you planning to do now?",
            pronunciationTip = "'හිතන් ඉන්නේ' uses clean hal-kirima 'න්' + 'ඉන්නේ'.",
            avoidBrokenForm = "ඔබ දැන් කුමක් කිරීමට බලාපොරොත්තු වන්නේද"
        ),
        SinhalaPhraseEntry(
            id = "fix_5",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "ඒක නම් මාර ලස්සනයි!",
            singlish = "ee-ka nam maa-ra las-sa-na-yi!",
            englishMeaning = "That's seriously gorgeous!",
            pronunciationTip = "Complete '-yi' at end of adjectives (ලස්සනයි, හොඳයි, නරකයි).",
            avoidBrokenForm = "එය ඉතා අලංකාර වේ / ලස්සන"
        ),
        SinhalaPhraseEntry(
            id = "fix_6",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "මම බලලා කියන්නම් හරිද.",
            singlish = "ma-ma ba-la-laa ki-yan-nam ha-ri-da.",
            englishMeaning = "Let me check and tell you, okay?",
            pronunciationTip = "Never chop 'බලලා' into 'බල' or 'කියන්නම්' into 'කියන්'.",
            avoidBrokenForm = "මම පරීක්ෂා කර දැනුම් දෙන්නෙමි"
        ),
        SinhalaPhraseEntry(
            id = "fix_7",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "ඔයා හරි, මටත් එහෙමම හිතුණා.",
            singlish = "o-yaa ha-ri, ma-tath e-he-ma-ma hi-thu-naa.",
            englishMeaning = "You're right, I thought the exact same thing.",
            pronunciationTip = "Full ending '-ණා' on හිතුණා.",
            avoidBrokenForm = "ඔබ නිවැරදියි, මටද එසේ සිතුණි"
        ),
        SinhalaPhraseEntry(
            id = "fix_8",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "අද දවස කොහොමද ගියේ? මහන්සිද ගොඩක්?",
            singlish = "a-da da-wa-sa ko-ho-ma-da gi-yee? ma-han-si-da go-dak?",
            englishMeaning = "How did today go? Are you super tired?",
            pronunciationTip = "Clean start on 'a-da', crisp '-yee' on ගියේ, clear '-da' question particle.",
            avoidBrokenForm = "අද දිනය කෙසේ ගත වූයේද? ඔබට වෙහෙසද?"
        ),
        SinhalaPhraseEntry(
            id = "fix_9",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "මෙන්න මේක තමයි මම හෙව්වේ!",
            singlish = "men-na mee-ka tha-ma-yi ma-ma hew-wee!",
            englishMeaning = "Here, this is the exact one I was looking for!",
            pronunciationTip = "Double 'nn' in මෙන්න and double 'ww' in හෙව්වේ.",
            avoidBrokenForm = "මා සෙවූ දෙය මෙය වේ"
        ),
        SinhalaPhraseEntry(
            id = "fix_10",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "පොඩ්ඩක් හෙමින් කියන්නකෝ, මට හරියට ඇහුණේ නෑ.",
            singlish = "pod-dak he-min ki-yan-na-koo, ma-ta ha-ri-ya-ta ae-hu-nee nae.",
            englishMeaning = "Say that a tiny bit slower, I didn't quite catch it.",
            pronunciationTip = "Never say stiff 'කරුණාකර නැවත පවසන්න'.",
            avoidBrokenForm = "කරුණාකර නැවත පවසන්න, මට නොඇසුණි"
        ),
        SinhalaPhraseEntry(
            id = "fix_11",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "අපි දැන් ඊළඟ එකට යමුද?",
            singlish = "a-pi daen ee-la-nga e-ka-ta ya-mu-da?",
            englishMeaning = "Shall we move to the next one now?",
            pronunciationTip = "Notice sanyaka ඟ in ඊළඟ (ee-la-nga).",
            avoidBrokenForm = "අපි ඊළඟ පියවර වෙත යොමු වෙමු"
        ),
        SinhalaPhraseEntry(
            id = "fix_12",
            category = SinhalaCategory.FIX_BROKEN_AI,
            sinhala = "හරිම සතුටුයි අප්පා ඒක අහන්නත්!",
            singlish = "ha-ri-ma sa-thu-tu-yi ap-paa ee-ka a-han-nath!",
            englishMeaning = "Makes me so happy just hearing that!",
            pronunciationTip = "Keep final '-nath' clean without trailing vowel.",
            avoidBrokenForm = "එය ඇසීමෙන් මම අතිශයින් සතුටු වෙමි"
        )
    )

    fun entriesByCategory(
        category: SinhalaCategory,
        customPhrases: List<SinhalaPhraseEntry>
    ): List<SinhalaPhraseEntry> = when (category) {
        SinhalaCategory.CUSTOM -> customPhrases
        else -> entries.filter { it.category == category }
    }

    fun allEntries(customPhrases: List<SinhalaPhraseEntry>): List<SinhalaPhraseEntry> =
        customPhrases + entries

    /**
     * Builds the deep phonetic, morphological, and anti-broken-Sinhala instruction block
     * injected at Live connection setup and rotated cleanly so the AI always starts and
     * finishes every Sinhala word completely in genuine Sri Lankan casual speech.
     */
    fun buildSinhalaTrainingPrompt(
        customPhrases: List<SinhalaPhraseEntry> = emptyList(),
        rotationSeed: Int = 0
    ): String {
        val fixRules = entries.filter { it.category == SinhalaCategory.FIX_BROKEN_AI }
        val verbSamples = entries.filter { it.category == SinhalaCategory.VERBS_CONJUGATION }
        val casualSamples = entries.filter {
            it.category == SinhalaCategory.BESTIE_FLIRTY ||
                it.category == SinhalaCategory.PARTICLES_SLANG ||
                it.category == SinhalaCategory.SCREEN_SINGLISH
        }

        val pickedFixes = rotateSlice(fixRules, rotationSeed, 8).joinToString("\n") {
            "  • NEVER say \"${it.avoidBrokenForm}\" → SAY \"${it.sinhala}\""
        }
        val pickedVerbs = rotateSlice(verbSamples, rotationSeed, 6).joinToString("\n") {
            "  • ${it.sinhala} (${it.englishMeaning})"
        }
        val pickedCasual = rotateSlice(casualSamples, rotationSeed, 10).joinToString("\n") {
            "  • \"${it.sinhala}\" — ${it.englishMeaning}"
        }
        val customBlock = if (customPhrases.isNotEmpty()) {
            "\n- USER'S CUSTOM SINHALA WORDS/SLANG TO USE NATURALLY:\n" +
                customPhrases.take(12).joinToString("\n") {
                    "  • \"${it.sinhala}\" (${it.singlish}) = ${it.englishMeaning}"
                }
        } else {
            ""
        }

        return """
            SRI LANKAN CASUAL SPOKEN SINHALA ARTICULATION & GRAMMAR DATABASE (CRITICAL):
            - WORD BOUNDARY INTEGRITY (ZERO BROKEN WORDS):
              1. START EVERY WORD CLEANLY: Pronounce the exact opening consonant or vowel firmly without clipping or slurring into the previous word (e.g. clear 'ඔ-' in ඔයා, 'ම-' in මම/මට, 'ඇ-' in ඇත්තද, 'තේ-' in තේරෙනවා).
              2. FINISH EVERY WORD COMPLETELY: Never truncate, drop, or swallow final Sinhala suffixes! Every verb/particle MUST reach its full ending: -නවා (-nawaa), -න්න (-nna), -න්නකෝ (-nnakoo), -න්නේ (-nnee), -ලා (-laa), -නම් (-nam), -ද (-da), -නේද (-needa), -යි (-yi).
              3. HAL-KIRIMA (්) DISCIPLINE: When a letter has ් (like මං, දැන්, බං, පුළුවන්, කමක්, පොඩ්ඩක්), STOP cleanly on that consonant — NEVER add a ghost "a/uh" vowel after it!
              4. SANYAKA & CONSONANT PRECISION: Pronounce ඟ, ඳ, ඬ, ඹ with smooth pre-nasalization (හොඳයි, ළඟ, අඬනවා, ඇඟ); keep dental ත/ද/න/ල distinct from curled retroflex ට/ඩ/ණ/ළ; hold double consonants (ත්ත, න්න, ප්ප, ස්ස, ක්ක, ඩ්ඩ) crisply!
              5. VOWEL LENGTH & ඇ/ඈ: Open front 'ඇ/ඈ' (නෑ, බෑ, දැන්, ඇත්තද) must sound bright like 'a' in 'cat/bad', never collapsed to 'e' or 'aa'.
            - STRICT SPOKEN REGISTER (කතා කරන සිංහල ONLY — ZERO LITERARY/NEWS PROSE):
              • NEVER use written grammar like කරනු ලැබේ, පවසන්නෙමි, ඔබ විසින්, සඳහා, හෙයින්, වේ, පිණිස.
              • Blend English app/UI terms with Sinhala glue: "[English Noun] + එක" (button එක, phone එක), "[Plural] + ටික" (comments ටික), "[Noun] + වලට / වල" (Settings වලට), "[Verb] + කරන්න / කරලා" (scroll කරලා).
            - SPOKEN VERB PARADIGMS TO USE ACCURATELY:
            $pickedVerbs
            - BROKEN AI FORMS TO AVOID VS. PERFECT CASUAL SINHALA:
            $pickedFixes
            - AUTHENTIC SRI LANKAN CONVERSATIONAL PHRASES (match this exact natural rhythm — vary freely, don't repeat verbatim):
            $pickedCasual$customBlock
        """.trimIndent()
    }

    private fun <T> rotateSlice(list: List<T>, seed: Int, count: Int): List<T> {
        if (list.isEmpty()) return emptyList()
        val takeN = count.coerceAtMost(list.size)
        val start = ((seed % list.size) + list.size) % list.size
        return (0 until takeN).map { offset -> list[(start + offset) % list.size] }
    }
}
