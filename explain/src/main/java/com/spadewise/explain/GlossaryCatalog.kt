package com.spadewise.explain

/**
 * Term entry displayed on the in-app Glossary screen.
 */
data class GlossaryEntry(val id: String, val term: String, val summary: String, val example: String)

/**
 * Offline localized Call Bridge & Tutor strategy glossary entries.
 */
internal object GlossaryCatalog {
    fun entries(locale: ExplanationLocale): List<GlossaryEntry> =
        if (locale == ExplanationLocale.ES) ES_ENTRIES else EN_ENTRIES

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
            term = "Permanent Trump (Spades ♠)",
            summary = "Spades outrank every other suit. When void in the led suit, " +
                "a Spade wins the trick unless beaten by a higher Spade.",
            example = "Playing 2♠ when void in Hearts beats A♥.",
        ),
        GlossaryEntry(
            id = "follow_beat",
            term = "Follow Suit & Must Beat",
            summary = "Players must follow the led suit if able, trump with a Spade if void, " +
                "and beat the current winning card whenever a legal beating card is held.",
            example = "If 8♥ leads and you hold 3♥ and 10♥, you must play 10♥.",
        ),
        GlossaryEntry(
            id = "tolerance",
            term = "Tolerance Window",
            summary = "A call is made when tricks won land in [call, call + overTol]. " +
                "Falling below call - underTol or exceeding call + overTol busts the round.",
            example = "Call 4 with overTol 2 succeeds on 4, 5, or 6 tricks, but busts on 7 tricks.",
        ),
        GlossaryEntry(
            id = "guaranteed_vs_probable",
            term = "Guaranteed vs Probable Tricks",
            summary = "A trick is called guaranteed only when proven across every legal opponent deal. " +
                "An Ace of Hearts is probable, not guaranteed, if a rival can be void and hold a Spade.",
            example = "Holding A♠ and K♠ guarantees 2 tricks; " +
                "A♥ alone guarantees 0 tricks while Spades remain unseen.",
        ),
        GlossaryEntry(
            id = "suit_odds",
            term = "Suit-Length & Void Math",
            summary = "Uses exact hypergeometric combinatorics over unseen cards and opponent hand sizes " +
                "to measure the chance an opponent is void and ready to ruff.",
            example = "Holding 7 Hearts leaves 6 among 3 rivals; P(someone void) rises steeply.",
        ),
        GlossaryEntry(
            id = "void_inference",
            term = "Inferred Voids & Rank Caps",
            summary = "Whenever a player fails to follow suit, they are proven void. " +
                "Under Must-Beat, failing to beat a card proves they hold no higher card in that suit.",
            example = "Playing 5♦ under 9♦ proves the seat holds no Diamond above 8♦.",
        ),
        GlossaryEntry(
            id = "ev_blunder",
            term = "Expected Value (EV) & Blunders",
            summary = "EV is the average round score across consistent deals under the active RuleSet. " +
                "Moves losing >= 0.45 EV pts are flagged as blunders in Review.",
            example = "Ducking at your over-tolerance cap avoids a -4.00 pt bust swing.",
        ),
        GlossaryEntry(
            id = "removed_cards",
            term = "Out-of-Play Removed Cards",
            summary = "With 3, 5, or 6 players, 52 % n leftover cards are removed from the round " +
                "so every player gets an equal hand.",
            example = "In a 5-player game, 10 cards are dealt each and 2 cards stay out of play.",
        ),
    )
}
