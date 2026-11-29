package com.spadewise.explain

/**
 * Term entry displayed on the in-app Glossary screen.
 */
data class GlossaryEntry(val id: String, val term: String, val summary: String, val example: String)

/**
 * Offline localized Call Bridge & Tutor strategy glossary entries (English, Bangla, Spanish).
 */
internal object GlossaryCatalog {
    fun entries(locale: ExplanationLocale): List<GlossaryEntry> = when (locale) {
        ExplanationLocale.EN -> EN_ENTRIES
        ExplanationLocale.BN -> BN_ENTRIES
        ExplanationLocale.ES -> ES_ENTRIES
    }

    private val BN_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "ইস্কাবন তুরুপ (Spades ♠)",
            summary = "ইস্কাবন (♠) সবসময় তুরুপ বা ট্রাম্প। চাল দেওয়া রং হাতে না থাকলে " +
                "ইস্কাবন দিয়ে হাত জিততে পারবেন।",
            example = "হাতে হরতন (♥) না থাকলে ২♠ দিয়েও A♥ কাটা যায়।",
        ),
        GlossaryEntry(
            id = "follow_beat",
            term = "একই রং ও বড় কার্ড খেলা",
            summary = "চাল দেওয়া রং হাতে থাকলে সেই রংই দিতে হবে, আর সম্ভব হলে টেবিলের " +
                "বর্তমান বড় কার্ডটিকে হারাতে হবে।",
            example = "৮♥ চাল দিলে এবং আপনার হাতে ৩♥ ও ১০♥ থাকলে ১০♥ খেলতে হবে।",
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "নিরাপদ সীমা (Tolerance)",
            summary = "আপনি যত কল করবেন, তার থেকে অতিরিক্ত সীমার মধ্যে হাত জিতলে পয়েন্ট পাবেন। " +
                "কম বা সীমার বেশি জিতলে পয়েন্ট কাটা যাবে।",
            example = "৪ কল ও অতিরিক্ত সীমা ২ হলে ৪, ৫ বা ৬ হাত জিতলে সফল; ৭ হাত জিতলে ফেল (-৪)।",
        ),
        GlossaryEntry(
            id = "guaranteed_vs_probable",
            term = "নিশ্চিত বনাম সম্ভাব্য হাত",
            summary = "প্রতিপক্ষের যেকোনো কার্ড বণ্টনেও যে হাত নিশ্চিতভাবে জেতা যাবে, " +
                "শুধু তাকেই 'নিশ্চিত' বলা হয়।",
            example = "A♠ ও K♠ থাকলে ২টি হাত নিশ্চিত; তবে প্রতিপক্ষের হাতে ইস্কাবন থাকলে A♥ নিশ্চিত নয়।",
        ),
        GlossaryEntry(
            id = "suit_odds",
            term = "রং শেষ হওয়ার সম্ভাবনা",
            summary = "বাকি অজানা কার্ডগুলোর গাণিতিক হিসাব থেকে বোঝা যায় কোনো প্রতিপক্ষের " +
                "হাতে একটি রং শেষ হওয়ার ঝুঁকি কত।",
            example = "হাতে ৭টি হরতন থাকলে বাকি ৬টি ৩ জনের মধ্যে ভাগ হয় — শূন্য থাকার ঝুঁকি বেশি।",
        ),
        GlossaryEntry(
            id = "void_inference",
            term = "কার্ড দেখে অনুমান",
            summary = "কেউ চাল দেওয়া রং না দিলে নিশ্চিত হওয়া যায় তার হাতে ওই রং নেই। " +
                "বড় কার্ড দিতে না পারলে বোঝা যায় তার বড় কার্ড নেই।",
            example = "৯♦-এর ওপর কেউ ৫♦ দিলে বোঝা যায় তার হাতে ৯♦-এর বড় রুইতন নেই।",
        ),
        GlossaryEntry(
            id = "ev_blunder",
            term = "গড় স্কোর ও বড় ভুল",
            summary = "প্রতিটি চালের সম্ভাব্য গড় স্কোর হিসাব করে টিউটর সেরা চাল বেছে নেয়। " +
                "০.৪৫ পয়েন্টের বেশি হারালে তা বড় ভুল দেখায়।",
            example = "অতিরিক্ত হাত এড়াতে ছোট কার্ড ছাড়লে -৪.০০ পয়েন্টের ক্ষতি বাঁচানো যায়।",
        ),
        GlossaryEntry(
            id = "removed_cards",
            term = "খেলার বাইরে সরানো কার্ড",
            summary = "৩, ৫ বা ৬ জন খেললে সবাইকে সমান কার্ড দিতে বাকি কার্ডগুলো " +
                "রাউন্ডের বাইরে রাখা হয়।",
            example = "৫ জনের খেলায় সবাই ১০টি করে কার্ড পায় এবং ২টি কার্ড খেলার বাইরে থাকে।",
        ),
    )

    private val ES_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "Triunfo (Picas ♠)",
            summary = "Las picas son el triunfo permanente y vencen a cualquier otro palo " +
                "cuando no puedes asistir.",
            example = "Un 2♠ gana a un A♥ si estás fallo en corazones.",
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "Ventana de tolerancia",
            summary = "El canto se cumple entre [canto, canto + sobre-tolerancia]; " +
                "excederlo o quedar corto produce penalización.",
            example = "Con canto 4 y sobre-tolerancia 2, ganar 7 bazas produce fallo (-4).",
        ),
    )

    private val EN_ENTRIES: List<GlossaryEntry> = listOf(
        GlossaryEntry(
            id = "trump",
            term = "Spades Trump (♠)",
            summary = "Spades beat every other suit. If you have none of the led suit, " +
                "playing a Spade wins unless a higher Spade beats it.",
            example = "Playing 2♠ when you have no Hearts beats A♥.",
        ),
        GlossaryEntry(
            id = "follow_beat",
            term = "Follow Suit & Beat",
            summary = "You must play the led suit if you have it, trump with a Spade if you don't, " +
                "and beat the winning card whenever you legally can.",
            example = "If 8♥ leads and you hold 3♥ and 10♥, you must play 10♥.",
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "Safe Call Window",
            summary = "You score points when your tricks stay between your call and your extra-trick limit. " +
                "Falling short or winning too many extra tricks costs you your call.",
            example = "Call 4 with +2 limit scores on 4, 5, or 6 tricks, but busts on 7.",
        ),
        GlossaryEntry(
            id = "guaranteed_vs_probable",
            term = "Sure vs Likely Tricks",
            summary = "The Tutor only calls a trick guaranteed if no legal rival hand can stop it. " +
                "A side Ace is likely, not guaranteed, while rivals may still hold Spades.",
            example = "A♠ + K♠ guarantee 2 tricks; A♥ alone guarantees 0 while Spades are out.",
        ),
        GlossaryEntry(
            id = "suit_odds",
            term = "Suit-Void Risk",
            summary = "Exact card-counting math estimates how likely a rival is to have zero cards " +
                "in a suit and cut your high card with a Spade.",
            example = "Holding 7 Hearts leaves only 6 among 3 rivals — high chance someone can trump.",
        ),
        GlossaryEntry(
            id = "void_inference",
            term = "Reading Rival Hands",
            summary = "When a player can't follow suit, they are proven out of it. " +
                "Under Must-Beat, playing under the winning card proves they hold nothing higher.",
            example = "Playing 5♦ under 9♦ proves that player has no Diamond above 8♦.",
        ),
        GlossaryEntry(
            id = "ev_blunder",
            term = "Average Score & Big Mistakes",
            summary = "The Tutor simulates hundreds of legal deals to find the move with the highest average score. " +
                "Losing 0.45+ pts is flagged as a big mistake in Review.",
            example = "Ducking once at your extra-trick limit avoids a -4.00 pt bust.",
        ),
        GlossaryEntry(
            id = "removed_cards",
            term = "Cards Set Aside",
            summary = "With 3, 5, or 6 players, leftover cards are set aside so every seat starts with equal cards.",
            example = "In a 5-player round, each player gets 10 cards and 2 stay out of play.",
        ),
    )
}
