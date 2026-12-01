package com.spadewise.explain

import com.spadewise.engine.Card
import com.spadewise.engine.Rank
import com.spadewise.engine.Suit
import com.spadewise.tutor.ProbabilityMath

/**
 * Canonical beginner worked example built into `:explain` and viewable inside Level 2 & Guide:
 * "Why is the chance of drawing the Ace of Hearts (A♥) from a 52-card deck 1 in 52?"
 */
data class WorkedDeckExampleData(
    val title: String,
    val followUpTitle: String,
    val suitRows: List<Pair<Suit, List<Rank>>>,
    val targetCard: Card,
    val baseNumerator: Int,
    val baseDenominator: Int,
    val basePercentLabel: String,
    val followUpSeenCount: Int,
    val followUpDenominator: Int,
    val followUpPercentLabel: String,
    val steps: List<MathStep>,
)

object WorkedDeckExample {
    private val TARGET_CARD = Card(Suit.HEARTS, Rank.ACE)
    private const val DECK_SIZE = Card.DECK_SIZE
    private const val SEEN_CARDS = 10
    private const val REMAINING_AFTER_TEN = DECK_SIZE - SEEN_CARDS

    /** Exact combinatorial probability of drawing A♥ from a full 52-card deck (`1 / 52`). */
    fun exactDrawChance(): Double {
        val totalWays = ProbabilityMath.comb(DECK_SIZE, 1)
        val wantedWays = ProbabilityMath.comb(1, 1)
        return wantedWays / totalWays
    }

    /** Exact probability of drawing A♥ after seeing 10 other cards (`1 / 42`). */
    fun exactAfterSeeingTenChance(): Double {
        val totalWays = ProbabilityMath.comb(REMAINING_AFTER_TEN, 1)
        val wantedWays = ProbabilityMath.comb(1, 1)
        return wantedWays / totalWays
    }

    fun build(locale: ExplanationLocale = ExplanationLocale.EN): WorkedDeckExampleData = when (locale) {
        ExplanationLocale.BN -> buildBn()
        else -> buildEn()
    }

    private fun suitRows(): List<Pair<Suit, List<Rank>>> = Suit.entries.map { suit -> suit to Rank.entries.toList() }

    private fun buildEn(): WorkedDeckExampleData {
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "The question",
                body = "Why is the chance of drawing A♥ from a full deck 1 in 52?",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 2,
                title = "Why 52 cards total",
                body = "A standard deck has 4 suits (Spades, Hearts, Diamonds, Clubs) with 13 ranks each. " +
                    "4 x 13 = 52 total cards.",
                formula = "4 suits x 13 ranks = 52 cards",
            ),
            MathStep(
                stepNumber = 3,
                title = "Why 1 wanted card",
                body = "There is only one A♥ in the whole deck. The other 51 cards are all different.",
                formula = "Wanted = 1 card (A♥), Other cards = 51",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 4,
                title = "What chance means as a fraction",
                body = "Chance asks: out of all equally likely cards you could pull, how many match? " +
                    "Chance = wanted cards divided by all cards = 1/52.",
                formula = "Chance = 1 / 52",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 5,
                title = "Change 1/52 to a percent",
                body = "1 divided by 52 is about 0.019, which is about 2%. " +
                    "In plain counts, that is about 2 in 100 or about 1 in 50.",
                formula = "1 / 52 ≈ 0.019 -> about 2% (about 1 in 50)",
            ),
            MathStep(
                stepNumber = 6,
                title = "Follow-up: you already see 10 cards",
                body = "What if you already see 10 cards, and none of them is A♥? " +
                    "Now 52 - 10 = 42 unseen cards remain, and A♥ is one of them.",
                formula = "52 - 10 seen = 42 unseen cards left",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 7,
                title = "Updated chance: 1 in 42",
                body = "Now the chance is 1/42, which is about 2.4% (about 1 in 42, or about 2 in 84). " +
                    "Seeing other cards raises your chance slightly because fewer wrong cards remain.",
                formula = "1 / 42 ≈ 0.024 -> about 2.4% (about 1 in 42)",
                highlightedCards = listOf(TARGET_CARD),
            ),
        )
        return WorkedDeckExampleData(
            title = "Worked Example: Why is drawing A♥ 1 in 52?",
            followUpTitle = "Follow-up: 10 other cards seen -> 1 in 42",
            suitRows = suitRows(),
            targetCard = TARGET_CARD,
            baseNumerator = 1,
            baseDenominator = DECK_SIZE,
            basePercentLabel = "about 2% (about 2 in 100, or about 1 in 50)",
            followUpSeenCount = SEEN_CARDS,
            followUpDenominator = REMAINING_AFTER_TEN,
            followUpPercentLabel = "about 2.4% (about 1 in 42, or about 2 in 84)",
            steps = steps,
        )
    }

    private fun buildBn(): WorkedDeckExampleData {
        val steps = listOf(
            MathStep(
                stepNumber = 1,
                title = "মূল প্রশ্ন",
                body = "৫২ কার্ডের ডেক থেকে A♥ ওঠার সম্ভাবনা কেন ৫২ ভাগের ১ ভাগ (1 in 52)?",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 2,
                title = "কেন মোট ৫২টি কার্ড",
                body = "প্রতিটি ডেকের ৪টি রং (♠, ♥, ♦, ♣) এবং প্রতিটি রঙে ১৩টি করে কার্ড থাকে। ৪ x ১৩ = ৫২টি কার্ড।",
                formula = "৪টি রং x ১৩টি কার্ড = ৫২টি কার্ড",
            ),
            MathStep(
                stepNumber = 3,
                title = "কেন কাঙ্ক্ষিত কার্ড ১টি",
                body = "পুরো ডেকে A♥ কার্ড আছে ঠিক ১টি। বাকি ৫১টি কার্ড অন্য কার্ড।",
                formula = "কাঙ্ক্ষিত = ১টি (A♥), বাকি = ৫১টি",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 4,
                title = "ভগ্নাংশে সম্ভাবনা",
                body = "সম্ভাবনা = কাঙ্ক্ষিত কার্ড / মোট অজানা কার্ড = ১/৫২।",
                formula = "সম্ভাবনা = ১ / ৫২",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 5,
                title = "শতকরা হিসাব",
                body = "১-কে ৫২ দিয়ে ভাগ করলে হয় প্রায় ০.০১৯, অর্থাৎ প্রায় ২% (প্রায় ১০০-এ ২ বা ৫০-এ ১)।",
                formula = "১ / ৫২ ≈ ০.০১৯ -> প্রায় ২% (প্রায় ৫০-এ ১)",
            ),
            MathStep(
                stepNumber = 6,
                title = "যদি আপনি ১০টি কার্ড দেখে থাকেন",
                body = "ধরুন ১০টি কার্ড দেখা গেছে এবং কোনোটিই A♥ নয়। তাহলে বাকি অজানা কার্ড ৫২ - ১০ = ৪২টি।",
                formula = "৫২ - ১০ = ৪২টি অজানা কার্ড বাকি",
                highlightedCards = listOf(TARGET_CARD),
            ),
            MathStep(
                stepNumber = 7,
                title = "নতুন সম্ভাবনা: ৪২-এ ১",
                body = "এখন A♥ ওঠার সম্ভাবনা ১/৪২ বা প্রায় ২.৪% (প্রায় ৮৪-এ ২ বা ৪২-এ ১)। " +
                    "ভুল কার্ড কমে যাওয়ায় সম্ভাবনা সামান্য বেড়েছে।",
                formula = "১ / ৪২ ≈ ০.০২৪ -> প্রায় ২.৪% (৪২-এ ১)",
                highlightedCards = listOf(TARGET_CARD),
            ),
        )
        return WorkedDeckExampleData(
            title = "সহজ উদাহরণ: কেন A♥ ওঠার সম্ভাবনা ৫২-এ ১?",
            followUpTitle = "পরের ধাপ: ১০টি কার্ড দেখা হলে ৪২-এ ১",
            suitRows = suitRows(),
            targetCard = TARGET_CARD,
            baseNumerator = 1,
            baseDenominator = DECK_SIZE,
            basePercentLabel = "প্রায় ২% (প্রায় ১০০-এ ২ বা ৫০-এ ১)",
            followUpSeenCount = SEEN_CARDS,
            followUpDenominator = REMAINING_AFTER_TEN,
            followUpPercentLabel = "প্রায় ২.৪% (প্রায় ৪২-এ ১ বা ৮৪-এ ২)",
            steps = steps,
        )
    }
}
