package com.spadewise.explain

/** Single verified rule of thumb shown on the 1-page Table Cheat Card. */
data class CheatRuleItem(val id: String, val title: String, val ruleText: String, val mathBacking: String)

/** Clean mental-math fraction reference row (zero decimals). */
data class FractionGuideRow(val fractionLabel: String, val outOfHundredText: String, val meaning: String)

/** Complete 1-page printable/scannable Table Math Cheat Card. */
data class CheatCardData(
    val title: String,
    val subtitle: String,
    val suitCountFormula: String,
    val rulesOfThumb: List<CheatRuleItem>,
    val fractionTable: List<FractionGuideRow>,
)

/**
 * Verified live-table mental math rules of thumb and fraction conversions (zero calculator needed).
 */
object TableCheatCardCatalog {

    fun build(locale: ExplanationLocale = ExplanationLocale.EN): CheatCardData = when (locale) {
        ExplanationLocale.BN -> buildBn()
        else -> buildEn()
    }

    private fun buildEn(): CheatCardData = CheatCardData(
        title = "Table Math Cheat Card",
        subtitle = "No calculator needed — count to 13 and use simple round fractions",
        suitCountFormula = "Rule of 13: Unseen cards = 13 - cards in your hand - cards played in that suit",
        rulesOfThumb = listOf(
            CheatRuleItem(
                id = "top_spades",
                title = "Top Spades Chain",
                ruleText = "A♠, K♠, Q♠ in a connected chain from the Ace down are sure tricks.",
                mathBacking = "No card in the deck beats the highest unseen Spade.",
            ),
            CheatRuleItem(
                id = "ace_king_side",
                title = "Ace and King in the Same Suit",
                ruleText = "Holding A and K in a short non-Spade suit is almost sure when rivals hold that suit.",
                mathBacking = "With 3 to 5 cards held, about 4 in 5 times no rival starts with zero.",
            ),
            CheatRuleItem(
                id = "long_side_suit",
                title = "Long Non-Spade Suit (7 or More Cards)",
                ruleText = "Hold 7+ of a non-Spade suit = rivals hold few; high cards face trump danger.",
                mathBacking = "With 8 held and 5 left across 3 rivals, about 2 in 3 times someone has zero.",
            ),
            CheatRuleItem(
                id = "singleton_king",
                title = "Lone King (Singleton King)",
                ruleText = "A lone King only wins if the Ace was already played or nobody can beat or trump it.",
                mathBacking = "Without the Ace in your hand or played, a rival holds that Ace almost 10 in 10 times.",
            ),
            CheatRuleItem(
                id = "void_with_spades",
                title = "Zero in a Non-Spade Suit Plus Spades",
                ruleText = "Zero cards in a non-Spade suit while holding Spades gives an extra trick by trumping.",
                mathBacking = "As soon as someone leads that suit, you legally play a Spade to beat non-Spades.",
            ),
            CheatRuleItem(
                id = "play_last_advantage",
                title = "Playing Last on a Trick",
                ruleText = "Playing last lets you win with your cheapest winning card or save high cards when beaten.",
                mathBacking = "Zero rivals act after you, so you know the exact winning bar.",
            ),
            CheatRuleItem(
                id = "track_aces_spades",
                title = "Count Played Spades Out Loud",
                ruleText = "Count 13 Spades total; once all rival Spades are gone, your side Aces cannot be trumped.",
                mathBacking = "When 13 - your Spades - played Spades = 0, zero rival trumps remain.",
            ),
            CheatRuleItem(
                id = "guard_tolerance",
                title = "Do Not Exceed Your Call Limit",
                ruleText = "After you win enough tricks to meet your call, some rules punish extra tricks. " +
                    "If your extra-trick limit is 0, play low cards so you do not win more tricks than your call.",
                mathBacking = "Exceeding your extra-trick limit costs your full bid in points.",
            ),
        ),
        fractionTable = listOf(
            FractionGuideRow("1 in 2", "half the time", "Coin-flip odds — about 5 out of 10"),
            FractionGuideRow("1 in 3", "one out of three", "Happens often — about 3 out of 10"),
            FractionGuideRow("2 in 3", "two out of three", "Strong odds — about 7 out of 10"),
            FractionGuideRow("1 in 4", "one quarter", "Uncommon — about 3 out of 10"),
            FractionGuideRow("3 in 4", "three quarters", "Likely — about 8 out of 10"),
            FractionGuideRow("1 in 5", "one out of five", "Occasional — 2 out of 10"),
            FractionGuideRow("4 in 5", "four out of five", "Very likely — 8 out of 10"),
            FractionGuideRow("1 in 10", "one out of ten", "Rare — 1 out of 10"),
            FractionGuideRow("9 in 10", "nine out of ten", "Almost certain — 9 out of 10"),
        ),
    )

    private fun buildBn(): CheatCardData = CheatCardData(
        title = "টেবিল গণিতের সহজ চিট-কার্ড",
        subtitle = "ক্যালকুলেটর ছাড়াই ১৩ থেকে বিয়োগ ও সহজ ভগ্নাংশ ব্যবহার করুন",
        suitCountFormula = "১৩-এর নিয়ম: বাইরে বাকি কার্ড = ১৩ - আপনার হাতের কার্ড - টেবিলে খেলা কার্ড",
        rulesOfThumb = listOf(
            CheatRuleItem(
                id = "top_spades",
                title = "টানা বড় ইস্কাবন",
                ruleText = "A♠ থেকে নিচের দিকে টানা সব বড় ইস্কাবন নিশ্চিত হাত জেতে।",
                mathBacking = "বাকি কোনো কার্ডই এর চেয়ে বড় হতে পারে না।",
            ),
            CheatRuleItem(
                id = "long_side_suit",
                title = "লম্বা রং (৭+ কার্ড)",
                ruleText = "একই রঙের ৭টি বা বেশি কার্ড থাকলে প্রতিপক্ষের হাতে কম থাকে — ইস্কাবন দিয়ে কাটার ঝুঁকি বেশি।",
                mathBacking = "৮টি হাতে থাকলে বাকি ৫টির কারণে ৩ জনে ২ বার কারো ওই রং শূন্য থাকে।",
            ),
            CheatRuleItem(
                id = "singleton_king",
                title = "একা কিং (Singleton King)",
                ruleText = "একটি মাত্র কিং থাকলে শুধু টেক্কা (A) খেলা হয়ে গেলে বা কেউ কাটতে না পারলে জিতবে।",
                mathBacking = "টেক্কা বাইরে থাকলে প্রতিপক্ষ বড় কার্ড দিয়ে সহজেই ধরে ফেলে।",
            ),
            CheatRuleItem(
                id = "void_with_spades",
                title = "কোনো রং শূন্য + হাতে ইস্কাবন",
                ruleText = "অন্য একটি রং হাতে না থাকলে এবং হাতে ইস্কাবন থাকলে সেই রঙে তুরুপ করে হাত জেতা যায়।",
                mathBacking = "যেকোনো ইস্কাবন অন্য সব রঙের টেক্কাকেও হারায়।",
            ),
        ),
        fractionTable = listOf(
            FractionGuideRow("প্রায় ২-এ ১", "অর্ধেক সময়", "১০-এ ৫ বার ঘটার মতো সম্ভাবনা"),
            FractionGuideRow("প্রায় ৩-এ ১", "তিন ভাগের এক ভাগ", "১০-এ প্রায় ৩ বার ঘটে"),
            FractionGuideRow("প্রায় ৩-এ ২", "তিন ভাগের দুই ভাগ", "১০-এ প্রায় ৭ বার ঘটে"),
            FractionGuideRow("প্রায় ৪-এ ১", "চার ভাগের এক ভাগ", "কম ঘটে — ১০-এ ২ বা ৩ বার"),
            FractionGuideRow("প্রায় ৫-এ ১", "পাঁচ ভাগের এক ভাগ", "১০-এ ২ বার ঘটে"),
            FractionGuideRow("প্রায় ১০-এ ১", "দশ ভাগের এক ভাগ", "খুব কম — ১০-এ ১ বার"),
            FractionGuideRow("প্রায় ১০-এ ৯", "দশ ভাগের নয় ভাগ", "প্রায় নিশ্চিত — ১০-এ ৯ বার"),
        ),
    )
}
