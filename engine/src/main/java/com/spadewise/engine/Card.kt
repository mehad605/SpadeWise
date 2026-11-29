package com.spadewise.engine

/**
 * Playing card suit. [SPADES] is the permanent trump suit in Call Bridge / Call Break.
 *
 * @property symbol Standard Unicode suit glyph.
 * @property code Single-character canonical serialization code.
 * @property displayName Human-readable English suit name.
 */
enum class Suit(val symbol: String, val code: String, val displayName: String) {
    CLUBS("♣", "C", "Clubs"),
    DIAMONDS("♦", "D", "Diamonds"),
    HEARTS("♥", "H", "Hearts"),
    SPADES("♠", "S", "Spades"),
    ;

    /** True when this suit is permanent trump ([SPADES]). */
    val isTrump: Boolean
        get() = this == SPADES

    companion object {
        /** Lookup suit by its canonical single-letter [code] (`C`, `D`, `H`, `S`). */
        fun fromCode(code: String): Suit = entries.firstOrNull { it.code == code }
            ?: throw IllegalArgumentException("Unknown suit code: $code")
    }
}

/**
 * Playing card rank ordered from [TWO] (lowest) to [ACE] (highest).
 *
 * @property strength Numeric strength used for trick comparison (`2..14`).
 * @property label Compact rank label shown on card corner indices.
 * @property displayName Full English rank name for explanations and accessibility.
 */
enum class Rank(val strength: Int, val label: String, val displayName: String) {
    TWO(2, "2", "Two"),
    THREE(3, "3", "Three"),
    FOUR(4, "4", "Four"),
    FIVE(5, "5", "Five"),
    SIX(6, "6", "Six"),
    SEVEN(7, "7", "Seven"),
    EIGHT(8, "8", "Eight"),
    NINE(9, "9", "Nine"),
    TEN(10, "10", "Ten"),
    JACK(11, "J", "Jack"),
    QUEEN(12, "Q", "Queen"),
    KING(13, "K", "King"),
    ACE(14, "A", "Ace"),
    ;

    /** True for court cards (Jack, Queen, King). */
    val isCourt: Boolean
        get() = this == JACK || this == QUEEN || this == KING

    /** True for honor cards (Jack, Queen, King, Ace). */
    val isHonor: Boolean
        get() = strength >= JACK.strength

    companion object {
        /** Lookup rank by its index [label] (`2..10`, `J`, `Q`, `K`, `A`). */
        fun fromLabel(label: String): Rank = entries.firstOrNull { it.label == label }
            ?: throw IllegalArgumentException("Unknown rank label: $label")
    }
}

/**
 * Immutable standard 52-card playing card.
 *
 * @property suit Suit of the card.
 * @property rank Rank of the card.
 */
data class Card(val suit: Suit, val rank: Rank) : Comparable<Card> {
    /** Compact unique card identifier in `0..51`. */
    val id: Int
        get() = suit.ordinal * RANKS_PER_SUIT + rank.ordinal

    /** Canonical ASCII code such as `"AS"`, `"10H"`, or `"2C"`. */
    val code: String
        get() = "${rank.label}${suit.code}"

    /** Short glyph representation such as `"A♠"` or `"10♥"`. */
    val shortLabel: String
        get() = "${rank.label}${suit.symbol}"

    /** Spoken description suitable for TalkBack and explanations (e.g., `"Ace of Spades"`). */
    val spokenName: String
        get() = "${rank.displayName} of ${suit.displayName}"

    override fun compareTo(other: Card): Int {
        val suitCmp = suit.ordinal.compareTo(other.suit.ordinal)
        return if (suitCmp != 0) suitCmp else rank.strength.compareTo(other.rank.strength)
    }

    override fun toString(): String = shortLabel

    companion object {
        /** Number of ranks in a standard suit. */
        const val RANKS_PER_SUIT: Int = 13

        /** Total number of cards in a standard deck. */
        const val DECK_SIZE: Int = 52

        /** All 52 cards in deterministic canonical order (`0..51`). */
        val FULL_DECK: List<Card> =
            Suit.entries.flatMap { s -> Rank.entries.map { r -> Card(s, r) } }

        /** Fast lookup table indexed by [Card.id]. */
        private val BY_ID: Array<Card> = FULL_DECK.toTypedArray()

        /** Returns the card matching compact [id] in `0..51`. */
        fun fromId(id: Int): Card {
            require(id in 0 until DECK_SIZE) { "Card id out of range: $id" }
            return BY_ID[id]
        }

        /** Parses a canonical card [code] such as `"AS"` or `"10D"`. */
        fun parse(code: String): Card {
            require(code.length in 2..3) { "Invalid card code: $code" }
            val suitCode = code.takeLast(1)
            val rankLabel = code.dropLast(1)
            return Card(Suit.fromCode(suitCode), Rank.fromLabel(rankLabel))
        }
    }
}
