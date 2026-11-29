package com.spadewise.explain

import com.spadewise.tutor.BotPolicy
import java.util.Locale

/**
 * Supported localization bundles for tutor explanations and glossary content.
 */
enum class ExplanationLocale {
    EN,
    ES,
}

/**
 * Localizable message template bundle used by [ExplanationBuilder].
 */
data class TemplateBundle(
    val bidHeadline: String,
    val playHeadlineGuaranteed: String,
    val playHeadlineProbable: String,
    val guaranteedHeading: String,
    val guaranteedSome: String,
    val guaranteedNone: String,
    val suitMathHeading: String,
    val suitMathBody: String,
    val suitMathRemovedNote: String,
    val voidHeading: String,
    val voidProvenItem: String,
    val voidRiskItem: String,
    val voidNoneBody: String,
    val turnOrderHeading: String,
    val turnOrderBidFirst: String,
    val turnOrderBidMiddle: String,
    val turnOrderBidLast: String,
    val turnOrderPlayLead: String,
    val turnOrderPlayMiddle: String,
    val turnOrderPlayLast: String,
    val callEvHeading: String,
    val callEvSummary: String,
    val callProgressSummary: String,
    val candidatesHeading: String,
    val opponentHeading: String,
    val opponentFirstRound: String,
    val opponentProfileLine: String,
    val policyLabels: Map<BotPolicy, String>,
)

/**
 * Static registry of offline localization bundles.
 */
object TemplateCatalog {
    private val EN = TemplateBundle(
        bidHeadline = "Recommend calling {call} (expected {ev} pts, ~{expTricks} tricks)",
        playHeadlineGuaranteed = "Play {card} — guaranteed to win this trick (EV {ev} pts)",
        playHeadlineProbable = "Play {card} — {winPct}% chance to win this trick (EV {ev} pts)",
        guaranteedHeading = "Guaranteed vs probable tricks",
        guaranteedSome = "{guaranteed} trick(s) mathematically proven ({cards}); " +
            "{probable} additional probable trick(s) (expected total {expTricks}).",
        guaranteedNone = "0 tricks mathematically proven (unseen trumps or ruff risk remain); " +
            "expected {expTricks} probable trick(s).",
        suitMathHeading = "Suit-length & remaining cards",
        suitMathBody = "I hold {held} {suit}, {remaining} remain among {opponents} player(s), " +
            "P(someone void) = {voidPct}% (trump threat {trumpPct}%). " +
            "Played: {played}, unseen: {unseen}.",
        suitMathRemovedNote = " Out-of-play removed cards: {removed}.",
        voidHeading = "Inferred voids",
        voidProvenItem = "{player} is proven void in {suit} ({reason})",
        voidRiskItem = "{player} has {pct}% void risk in {suit}",
        voidNoneBody = "No opponent is proven void yet; highest estimated void risk in {suit} is {pct}%.",
        turnOrderHeading = "Turn order & seat position",
        turnOrderBidFirst = "Bidding 1st of {total} seats " +
            "(blind bid, holds opening lead advantage over {handSize} tricks).",
        turnOrderBidMiddle = "Bidding #{pos} of {total} seats " +
            "({announced} prior bid(s) totaling {sumBids} of {handSize} tricks).",
        turnOrderBidLast = "Bidding last (#{pos} of {total}) with full bid visibility: " +
            "prior bids total {sumBids} of {handSize} tricks.",
        turnOrderPlayLead = "Leading the trick (1st of {total} seats): " +
            "sets the lead suit and tests opponent voids.",
        turnOrderPlayMiddle = "Acting #{pos} of {total} seats: " +
            "opponents behind may still overtake or trump.",
        turnOrderPlayLast = "Acting last (#{pos} of {total} seats): " +
            "full table visibility enables exact cheapest win or safe duck.",
        callEvHeading = "Call EV comparison",
        callEvSummary = "Call {call}: EV {ev} pts ({makePct}% make, {underPct}% under-bust, " +
            "{overPct}% over-bust). Neighbours: {neighbours}.",
        callProgressSummary = "Active call {call}: {won} won, need {needed} more, " +
            "{headroom} overtrick headroom ({remaining} tricks left). Call EV refs: {neighbours}.",
        candidatesHeading = "Top candidate cards",
        opponentHeading = "Opponent tendencies",
        opponentFirstRound = "Round 1 baseline: modeling balanced mix of optimal, greedy, cautious, and noisy play.",
        opponentProfileLine = "{player}: {policy} ({rounds} rd, bid bias {bias}, bust {bustPct}%)",
        policyLabels = mapOf(
            BotPolicy.OPTIMAL to "balanced/tactical",
            BotPolicy.GREEDY to "aggressive bidder",
            BotPolicy.CAUTIOUS to "conservative bidder",
            BotPolicy.NOISY to "volatile player",
        ),
    )

    private val ES = TemplateBundle(
        bidHeadline = "Recomendar cantar {call} (VE {ev} pts, ~{expTricks} bazas)",
        playHeadlineGuaranteed = "Jugar {card} — baza garantizada (VE {ev} pts)",
        playHeadlineProbable = "Jugar {card} — {winPct}% prob. de ganar la baza (VE {ev} pts)",
        guaranteedHeading = "Bazas garantizadas vs probables",
        guaranteedSome = "{guaranteed} baza(s) probada(s) ({cards}); " +
            "{probable} baza(s) probable(s) extra (total esperado {expTricks}).",
        guaranteedNone = "0 bazas probadas matemáticamente; se esperan {expTricks} bazas probables.",
        suitMathHeading = "Distribución del palo y cartas restantes",
        suitMathBody = "Tengo {held} de {suit}, quedan {remaining} entre {opponents} jugador(es), " +
            "P(alguien fallo) = {voidPct}% (riesgo triunfo {trumpPct}%). " +
            "Jugadas: {played}, sin ver: {unseen}.",
        suitMathRemovedNote = " Cartas retiradas fuera de juego: {removed}.",
        voidHeading = "Fallos inferidos",
        voidProvenItem = "{player} está probado sin {suit} ({reason})",
        voidRiskItem = "{player} tiene {pct}% riesgo de fallo en {suit}",
        voidNoneBody = "Ningún rival probado sin palo aún; mayor riesgo de fallo en {suit}: {pct}%.",
        turnOrderHeading = "Orden de turno y asiento",
        turnOrderBidFirst = "Cantando 1.º de {total} asientos " +
            "(ventaja de salida inicial en {handSize} bazas).",
        turnOrderBidMiddle = "Cantando #{pos} de {total} " +
            "({announced} canto(s) previo(s), suma {sumBids} de {handSize}).",
        turnOrderBidLast = "Cantando último (#{pos} de {total}): " +
            "cantos previos suman {sumBids} de {handSize} bazas.",
        turnOrderPlayLead = "Saliendo en la baza (1.º de {total}): fija el palo y presiona fallos.",
        turnOrderPlayMiddle = "Turno #{pos} de {total}: " +
            "rivales detrás aún pueden superar o fallar con picas.",
        turnOrderPlayLast = "Último turno (#{pos} de {total}): " +
            "visibilidad completa para ganar barato o ceder.",
        callEvHeading = "Comparación VE de cantos",
        callEvSummary = "Canto {call}: VE {ev} pts ({makePct}% éxito, {underPct}% corto, " +
            "{overPct}% exceso). Vecinos: {neighbours}.",
        callProgressSummary = "Canto activo {call}: {won} ganadas, faltan {needed}, " +
            "margen extra {headroom} ({remaining} restantes). Ref. cantos: {neighbours}.",
        candidatesHeading = "Mejores cartas candidatas",
        opponentHeading = "Perfil de rivales",
        opponentFirstRound = "Ronda 1 base: mezcla equilibrada de estilos óptimos, agresivos y cautelosos.",
        opponentProfileLine = "{player}: {policy} ({rounds} rds, sesgo {bias}, fallos {bustPct}%)",
        policyLabels = mapOf(
            BotPolicy.OPTIMAL to "táctico equilibrado",
            BotPolicy.GREEDY to "agresivo",
            BotPolicy.CAUTIOUS to "conservador",
            BotPolicy.NOISY to "volátil",
        ),
    )

    /** Returns the [TemplateBundle] for [locale]. */
    fun forLocale(locale: ExplanationLocale): TemplateBundle = when (locale) {
        ExplanationLocale.EN -> EN
        ExplanationLocale.ES -> ES
    }

    /** Replaces `{key}` placeholders in [template] with [params]. */
    fun render(template: String, params: Map<String, String>): String {
        var result = template
        for ((k, v) in params) {
            result = result.replace("{$k}", v)
        }
        return result
    }

    /** Formats a numeric value with two decimal places in a locale-stable way. */
    fun fmt2(value: Double): String = String.format(Locale.US, "%.2f", value)

    /** Formats a signed numeric value (`+0.35`, `-0.20`, `0.00`). */
    fun fmtSigned(value: Double): String = if (value > 0.0) "+${fmt2(value)}" else fmt2(value)

    /** Formats a probability `0..1` as an integer percentage `0..100`. */
    fun fmtPct(prob: Double): String = String.format(Locale.US, "%.0f", (prob.coerceIn(0.0, 1.0) * 100.0))
}
