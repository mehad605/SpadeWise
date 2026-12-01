package com.spadewise.explain

/**
 * Term entry displayed on the in-app Glossary screen and in interactive 1-sentence tooltips.
 */
data class GlossaryEntry(
    val id: String,
    val term: String,
    val summary: String,
    val example: String,
    val oneSentenceTooltip: String = summary,
    val matchKeywords: List<String> = emptyList(),
)

/**
 * Offline localized Call Bridge & Tutor strategy glossary entries (English, Bangla, Spanish).
 */
internal object GlossaryCatalog {
    fun entries(locale: ExplanationLocale): List<GlossaryEntry> = when (locale) {
        ExplanationLocale.EN -> EN_ENTRIES
        ExplanationLocale.BN -> BN_ENTRIES
        ExplanationLocale.ES -> ES_ENTRIES
    }

    /** Returns unique glossary tooltip references for game terms mentioned in [text]. */
    fun findMentionedTerms(text: String, locale: ExplanationLocale): List<GlossaryTooltipRef> {
        val lower = text.lowercase()
        val indexed = when (locale) {
            ExplanationLocale.EN -> EN_INDEX
            ExplanationLocale.BN -> BN_INDEX
            ExplanationLocale.ES -> ES_INDEX
        }
        return indexed.mapNotNull { item ->
            if (item.second.any { kw -> lower.contains(kw) }) item.first else null
        }
    }

    private val EN_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "Trump (Spades ♠)",
            summary = "Spades are always trump, meaning any Spade beats other suits when you cannot follow suit.",
            example = "Playing 2♠ when you have no Hearts beats A♥.",
            oneSentenceTooltip = "Spades are always trump, meaning any Spade beats any non-Spade card.",
            matchKeywords = listOf("trump", "spade"),
        ),
        GlossaryEntry(
            id = "trick",
            term = "Trick",
            summary = "A trick is one turn around the table where everyone plays one card and the best wins.",
            example = "If players play 4♥, 9♥, Q♥, and 7♥, Q♥ wins the trick.",
            oneSentenceTooltip = "A trick is one round of cards where each player plays one card and the highest wins.",
            matchKeywords = listOf("trick"),
        ),
        GlossaryEntry(
            id = "bid",
            term = "Bid / Call",
            summary = "Your bid (or call) is how many tricks you promise to win during the round.",
            example = "If you call 4, you must win at least 4 tricks to earn points.",
            oneSentenceTooltip = "Your bid or call is the number of tricks you promise to win this round.",
            matchKeywords = listOf("bid", "call"),
        ),
        GlossaryEntry(
            id = "lead",
            term = "Lead",
            summary = "To lead means playing the first card of a trick, setting the suit others must match.",
            example = "Leading 10♦ means other players must play a Diamond if they have one.",
            oneSentenceTooltip = "To lead means playing the first card of a trick, setting the suit others must match.",
            matchKeywords = listOf("lead", "led"),
        ),
        GlossaryEntry(
            id = "follow_suit",
            term = "Follow Suit",
            summary = "Following suit means playing a card of the same suit as the first card played on the trick.",
            example = "When 8♥ leads and you hold 3♥ and K♠, you must play 3♥ to follow suit.",
            oneSentenceTooltip = "Following suit means playing a card matching the suit led first on the trick.",
            matchKeywords = listOf("follow suit", "follow the led suit", "follow"),
        ),
        GlossaryEntry(
            id = "void",
            term = "Void",
            summary = "Being void in a suit means holding zero cards of that suit.",
            example = "If you hold zero Clubs, you are void in Clubs and can trump with a Spade.",
            oneSentenceTooltip = "Being void in a suit means you hold zero cards of that suit.",
            matchKeywords = listOf("void", "zero cards", "out of"),
        ),
        GlossaryEntry(
            id = "overtrump",
            term = "Overtrump",
            summary = "Overtrumping means playing a higher Spade to beat a Spade already played on the trick.",
            example = "If a rival played 5♠ on a Heart lead, playing 9♠ overtrumps and wins.",
            oneSentenceTooltip = "Overtrumping means playing a higher Spade to beat a Spade already on the trick.",
            matchKeywords = listOf("overtrump", "higher spade"),
        ),
        GlossaryEntry(
            id = "discard",
            term = "Discard",
            summary = "Discarding means playing a low side-suit card when you cannot follow suit and cannot win.",
            example = "Playing 2♣ on a Diamond lead when you have zero Diamonds and zero Spades.",
            oneSentenceTooltip = "Discarding means dropping a weak non-trump card when you cannot follow suit or win.",
            matchKeywords = listOf("discard", "throw away", "save"),
        ),
        GlossaryEntry(
            id = "singleton",
            term = "Singleton",
            summary = "A singleton is having only one card of a suit in your whole hand.",
            example = "Holding only K♥ in Hearts means K♥ is a singleton King.",
            oneSentenceTooltip = "A singleton is having just one card of a suit in your hand.",
            matchKeywords = listOf("singleton", "lone"),
        ),
        GlossaryEntry(
            id = "honors",
            term = "Honors",
            summary = "Honors are the four highest cards in each suit: Jack, Queen, King, and Ace.",
            example = "If a hand has zero J, Q, K, or A cards, weak-hand redeal rules can redeal the round.",
            oneSentenceTooltip = "Honors are the four highest ranks in a suit: Jack, Queen, King, and Ace.",
            matchKeywords = listOf("honor", "face card"),
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "Tolerance (Extra-Trick Limit)",
            summary = "Tolerance is how many extra tricks above your call you can win safely without busting.",
            example = "Call 4 with +3 tolerance scores on 4, 5, 6, or 7 tricks, and busts on 8.",
            oneSentenceTooltip = "Tolerance sets how many extra tricks past your bid stay safe before you lose points.",
            matchKeywords = listOf("tolerance", "extra-trick", "limit"),
        ),
        GlossaryEntry(
            id = "bust",
            term = "Bust",
            summary = "You bust when you win too few or too many tricks for your call, losing your bid in points.",
            example = "Calling 5 and winning only 4 tricks scores -5 points.",
            oneSentenceTooltip = "You bust when your trick count misses your safe call window and loses points.",
            matchKeywords = listOf("bust", "miss your call"),
        ),
        GlossaryEntry(
            id = "guaranteed_vs_probable",
            term = "Sure vs Likely Tricks",
            summary = "The Tutor only calls a trick sure if no legal rival hand can ever beat it.",
            example = "A♠ and K♠ are sure winners; A♥ alone is not sure while Spades remain out.",
            oneSentenceTooltip = "A sure trick cannot lose against any legal rival cards, unlike a likely trick.",
            matchKeywords = listOf("sure trick", "guaranteed"),
        ),
        GlossaryEntry(
            id = "removed_cards",
            term = "Cards Set Aside",
            summary = "With 3, 5, or 6 players, leftover cards are set aside so every player starts with equal cards.",
            example = "With 5 players, everyone gets 10 cards and 2 cards stay out of play.",
            oneSentenceTooltip = "Leftover cards from 52 divided by player count are set aside so hands start equal.",
            matchKeywords = listOf("set aside", "removed"),
        ),
    )

    private val BN_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "তুরুপ (ইস্কাবন ♠)",
            summary = "ইস্কাবন (♠) সবসময় তুরুপ; চাল দেওয়া রং হাতে না থাকলে যেকোনো ইস্কাবন অন্য রঙের কার্ডকে হারায়।",
            example = "হাতে হরতন (♥) না থাকলে ২♠ দিয়েও A♥ কাটা যায়।",
            oneSentenceTooltip = "ইস্কাবন (♠) সবসময় তুরুপ — হাতে রং না থাকলে এটি অন্য সব কার্ডকে হারায়।",
            matchKeywords = listOf("তুরুপ", "ইস্কাবন", "trump"),
        ),
        GlossaryEntry(
            id = "trick",
            term = "হাত (Trick)",
            summary = "সবাই মিলে একটি করে কার্ড খেললে এক হাত হয় এবং সবচেয়ে বড় কার্ডটি হাত জেতে।",
            example = "সবাই হরতন দিলে যে সবচেয়ে বড় হরতন বা ইস্কাবন দেবে, সেই হাত জিতবে।",
            oneSentenceTooltip = "প্রতিজন একটি করে কার্ড খেললে এক হাত সম্পূর্ণ হয় এবং সেরা কার্ডটির মালিক হাত জেতে।",
            matchKeywords = listOf("হাত", "trick"),
        ),
        GlossaryEntry(
            id = "bid",
            term = "কল / ডাক (Bid)",
            summary = "রাউন্ডে আপনি অন্তত কতটি হাত জিতবেন তার পূর্বঘোষণাই আপনার কল।",
            example = "৪ কল করলে অন্তত ৪টি হাত জিতলে পয়েন্ট পাবেন।",
            oneSentenceTooltip = "এক রাউন্ডে আপনি কতগুলো হাত জিততে চান সেই ঘোষণাই আপনার কল বা বিড।",
            matchKeywords = listOf("কল", "ডাক", "call"),
        ),
        GlossaryEntry(
            id = "lead",
            term = "প্রথম চাল (Lead)",
            summary = "প্রতিটি হাতের প্রথম কার্ডটি খেলাকে লিড করা বলে; ওই কার্ডেই হাতের রং ঠিক হয়।",
            example = "১০♦ দিয়ে শুরু করলে বাকিদের হাতে রুইতন থাকলে রুইতনই দিতে হবে।",
            oneSentenceTooltip = "হাতের প্রথম কার্ডটি খেলাকে লিড বলা হয় এবং এতে ওই হাতের রং নির্ধারিত হয়।",
            matchKeywords = listOf("প্রথম চাল", "লিড", "lead"),
        ),
        GlossaryEntry(
            id = "follow_suit",
            term = "একই রং খেলা (Follow Suit)",
            summary = "প্রথম চালের রং হাতে থাকলে সেই একই রঙের কার্ড খেলা বাধ্যতামূলক।",
            example = "৮♥ চাল দিলে হাতে ৩♥ ও ১০♥ থাকলে ১০♥ বা ৩♥ খেলতে হবে।",
            oneSentenceTooltip = "প্রথম চালের রং হাতে থাকলে সেই রং থেকেই কার্ড খেলাকে ফলো স্যুট বলে।",
            matchKeywords = listOf("একই রং", "রং"),
        ),
        GlossaryEntry(
            id = "void",
            term = "রং শূন্য (Void)",
            summary = "হাতে নির্দিষ্ট কোনো রঙের একটিও কার্ড না থাকাকে সেই রঙে শূন্য (ভয়েড) বলে।",
            example = "চিড়িতন (♣) না থাকলে আপনি চিড়িতন শূন্য — ইস্কাবন দিয়ে কাটতে পারবেন।",
            oneSentenceTooltip = "হাতে কোনো রঙের একটিও কার্ড না থাকলে আপনি ওই রঙে শূন্য বা ভয়েড।",
            matchKeywords = listOf("শূন্য", "নেই", "void"),
        ),
        GlossaryEntry(
            id = "overtrump",
            term = "বড় তুরুপ দিয়ে কাটা (Overtrump)",
            summary = "টেবিলে কেউ ইস্কাবন দিয়ে কাটলে তার চেয়ে বড় ইস্কাবন খেলে হাত ছিনিয়ে নেওয়া।",
            example = "কেউ ৫♠ খেললে ৯♠ দিয়ে ওভারট্রাম্প করে হাত জেতা যায়।",
            oneSentenceTooltip = "প্রতিপক্ষের খেলা ইস্কাবনের চেয়ে বড় ইস্কাবন খেলে হাত জেতাকে ওভারট্রাম্প বলে।",
            matchKeywords = listOf("বড় ইস্কাবন", "ওভারট্রাম্প"),
        ),
        GlossaryEntry(
            id = "discard",
            term = "কার্ড ছাড়া (Discard)",
            summary = "হাত জেতা সম্ভব না হলে অপ্রয়োজনীয় ছোট কার্ড ফেলে বড় কার্ড বাঁচিয়ে রাখা।",
            example = "হাতে জেতার উপায় না থাকলে ২♣ ছেড়ে দেওয়া।",
            oneSentenceTooltip = "হাত জেতা না গেলে পরের হাতের জন্য বড় কার্ড বাঁচিয়ে ছোট কার্ড খেলাকে ডিসকার্ড বলে।",
            matchKeywords = listOf("বাঁচ", "ছাড়", "discard"),
        ),
        GlossaryEntry(
            id = "singleton",
            term = "একা কার্ড (Singleton)",
            summary = "পুরো হাতে কোনো রঙের মাত্র একটি কার্ড থাকলে তাকে সিঙ্গেলটন বলে।",
            example = "শুধু একটি K♥ হাতে থাকলে সেটি একা কিং বা সিঙ্গেলটন।",
            oneSentenceTooltip = "পুরো হাতে নির্দিষ্ট কোনো রঙের মাত্র একটিই কার্ড থাকাকে সিঙ্গেলটন বলে।",
            matchKeywords = listOf("একা", "মাত্র একটি"),
        ),
        GlossaryEntry(
            id = "honors",
            term = "বড় কার্ড (Honors)",
            summary = "প্রতিটি রঙের J, Q, K এবং A — এই চারটি কার্ডকে অনার বা বড় কার্ড বলে।",
            example = "কারো হাতে J, Q, K, A না থাকলে রি-ডিলের নিয়ম চালু থাকলে নতুন তাস দেওয়া হয়।",
            oneSentenceTooltip = "প্রতিটি রঙের জ্যাক (J), কুইন (Q), কিং (K) এবং টেক্কা (A)-কে অনার কার্ড বলে।",
            matchKeywords = listOf("বড় কার্ড", "অনার"),
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "নিরাপদ সীমা (Tolerance)",
            summary = "কলের চেয়ে কতটি পর্যন্ত অতিরিক্ত হাত জিতলে পয়েন্ট নিরাপদ থাকে তার সীমা।",
            example = "৪ কল ও +২ সীমা হলে ৪, ৫ বা ৬ হাত জিতলে সফল; ৭ হাত জিতলে ফেল।",
            oneSentenceTooltip = "কলের চেয়ে কতগুলো অতিরিক্ত হাত জিতলেও পয়েন্ট কাটা যাবে না তা টলারেন্স ঠিক করে।",
            matchKeywords = listOf("সীমা", "ছাড়", "tolerance"),
        ),
        GlossaryEntry(
            id = "bust",
            term = "কল ফেল বা বাস্ট (Bust)",
            summary = "কলের চেয়ে কম বা অতিরিক্ত সীমার বেশি হাত জিতলে কল নষ্ট হয়ে মাইনাস পয়েন্ট হয়।",
            example = "৪ কল করে ৩ হাত জিতলে -৪ পয়েন্ট কাটা যায়।",
            oneSentenceTooltip = "নিরাপদ সীমার কম বা বেশি হাত জিতলে কল ভেঙে মাইনাস পয়েন্ট হওয়াকে বাস্ট বলে।",
            matchKeywords = listOf("ফেল", "বাস্ট", "নষ্ট"),
        ),
    )

    private val ES_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "Triunfo (Picas ♠)",
            summary = "Las picas son el triunfo permanente y vencen a cualquier otro palo cuando no puedes asistir.",
            example = "Un 2♠ gana a un A♥ si no tienes corazones.",
            oneSentenceTooltip = "Las picas son el triunfo fijo y ganan a cualquier carta de otro palo.",
            matchKeywords = listOf("triunfo", "pica"),
        ),
        GlossaryEntry(
            id = "trick",
            term = "Baza",
            summary = "Una baza es una ronda donde cada jugador pone una carta y gana la carta más fuerte.",
            example = "Si juegan 4♥, 9♥ y Q♥, gana Q♥.",
            oneSentenceTooltip = "Una baza es una jugada completa de una carta por jugador.",
            matchKeywords = listOf("baza"),
        ),
        GlossaryEntry(
            id = "bid",
            term = "Canto / Apuesta",
            summary = "Tu canto es el número de bazas que prometes ganar en la ronda.",
            example = "Cantar 4 significa intentar ganar al menos 4 bazas.",
            oneSentenceTooltip = "Tu canto indica cuántas bazas prometes ganar en esta ronda.",
            matchKeywords = listOf("canto", "cantar"),
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "Tolerancia",
            summary = "Margen de bazas extra sobre tu canto que sigue siendo válido.",
            example = "Con canto 4 y tolerancia +2, ganar 7 bazas produce fallo (-4).",
            oneSentenceTooltip = "La tolerancia fija cuántas bazas extra puedes ganar sin perder puntos.",
            matchKeywords = listOf("tolerancia", "margen"),
        ),
    )

    private fun buildIndex(entries: List<GlossaryEntry>): List<Pair<GlossaryTooltipRef, List<String>>> =
        entries.map { entry ->
            val ref = GlossaryTooltipRef(
                id = entry.id,
                term = entry.term,
                oneSentenceDef = entry.oneSentenceTooltip,
            )
            val keywords = entry.matchKeywords.ifEmpty { listOf(entry.term) }.map { it.lowercase() }
            ref to keywords
        }

    private val EN_INDEX = buildIndex(EN_ENTRIES)
    private val BN_INDEX = buildIndex(BN_ENTRIES)
    private val ES_INDEX = buildIndex(ES_ENTRIES)
}
