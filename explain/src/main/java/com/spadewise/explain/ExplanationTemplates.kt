package com.spadewise.explain

import com.spadewise.tutor.BotPolicy
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Supported localization bundles for tutor explanations, UI strings, and glossary content.
 */
enum class ExplanationLocale {
    EN,
    BN,
    ES,
}

/**
 * Localizable message template bundle used by [ExplanationBuilder].
 */
data class TemplateBundle(
    val bidHeadline: String,
    val playHeadlineGuaranteed: String,
    val playHeadlineProbable: String,
    val playHeadlineSave: String,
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
 * Static registry of offline localization bundles (English, Bangla, Spanish).
 */
object TemplateCatalog {
    private val EN = TemplateBundle(
        bidHeadline = "Call {call} — avg {ev} pts (~{expTricks} tricks)",
        playHeadlineGuaranteed = "Play {card} — guaranteed win (avg {ev} pts)",
        playHeadlineProbable = "Play {card} — {winPct}% win chance (avg {ev} pts)",
        playHeadlineSave = "Play {card} — best card to save strength (avg {ev} pts)",
        guaranteedHeading = "Sure tricks vs likely tricks",
        guaranteedSome = "You have {guaranteed} sure trick{gPlural} ({cards}) plus about {probable} likely extra " +
            "(around {expTricks} total).",
        guaranteedNone = "No trick is guaranteed yet (opponents can still trump with Spades); " +
            "you can expect about {expTricks} tricks.",
        suitMathHeading = "Cards left in this suit",
        suitMathBody = "You hold {held} {suit}, with {remaining} left among {opponents} rivals — " +
            "P(someone out of {suit}) = {voidPct}% (trump danger {trumpPct}%). " +
            "Played: {played}, unseen: {unseen}.",
        suitMathRemovedNote = " Out-of-play cards: {removed}.",
        voidHeading = "Who might be out of a suit",
        voidProvenItem = "{player} is out of {suit} ({reason})",
        voidRiskItem = "{player} has a {pct}% chance of being out of {suit}",
        voidNoneBody = "No opponent is proven out of a suit yet; highest chance in {suit} is {pct}%.",
        turnOrderHeading = "Your seat advantage",
        turnOrderBidFirst = "You call 1st of {total} seats — you lead the first trick out of {handSize}.",
        turnOrderBidMiddle = "You call #{pos} of {total} seats " +
            "({announced} prior calls add up to {sumBids} of {handSize} tricks).",
        turnOrderBidLast = "You call last (#{pos} of {total}) after seeing every rival's call " +
            "(prior calls total {sumBids} of {handSize}).",
        turnOrderPlayLead = "You lead this trick (1st of {total}) — you pick the suit and test rivals.",
        turnOrderPlayMiddle = "You play #{pos} of {total} — rivals after you could still beat or trump.",
        turnOrderPlayLast = "You play last (#{pos} of {total}) — " +
            "seeing every card lets you win cheaply or duck safely.",
        callEvHeading = "Comparing calls",
        callEvSummary = "Calling {call} averages {ev} pts ({makePct}% chance to make, {underPct}% short, " +
            "{overPct}% over). Nearby calls: {neighbours}.",
        callProgressSummary = "Your call is {call}: {won} won, {needed} more needed, " +
            "{headroom} safe extra tricks left ({remaining} tricks to go). Call refs: {neighbours}.",
        candidatesHeading = "Top card choices",
        opponentHeading = "How opponents play",
        opponentFirstRound = "Round 1: assuming a natural mix of steady, aggressive, and cautious opponents.",
        opponentProfileLine = "{player}: {policy} ({rounds} rd, call style {bias}, miss rate {bustPct}%)",
        policyLabels = mapOf(
            BotPolicy.OPTIMAL to "steady player",
            BotPolicy.GREEDY to "bold bidder",
            BotPolicy.CAUTIOUS to "careful player",
            BotPolicy.NOISY to "unpredictable player",
        ),
    )

    private val ES = TemplateBundle(
        bidHeadline = "Recomendar cantar {call} (VE {ev} pts, ~{expTricks} bazas)",
        playHeadlineGuaranteed = "Jugar {card} — baza garantizada (VE {ev} pts)",
        playHeadlineProbable = "Jugar {card} — {winPct}% prob. de ganar la baza (VE {ev} pts)",
        playHeadlineSave = "Jugar {card} — ahorra cartas fuertes (VE {ev} pts)",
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
        ExplanationLocale.BN -> BanglaExplanationTemplates.BN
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
    fun fmt2(value: Double): String {
        val scaled = (value * 100.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absVal = abs(scaled)
        val whole = absVal / 100L
        val frac = (absVal % 100L).toString().padStart(2, '0')
        return "$sign$whole.$frac"
    }

    /** Formats a numeric value with one decimal place for friendlier plain-language summaries. */
    fun fmt1(value: Double): String {
        val scaled = (value * 10.0).roundToLong()
        val sign = if (scaled < 0L) "-" else ""
        val absVal = abs(scaled)
        val whole = absVal / 10L
        val frac = absVal % 10L
        return "$sign$whole.$frac"
    }

    /** Formats a signed numeric value (`+0.35`, `-0.20`, `0.00`). */
    fun fmtSigned(value: Double): String = if (value > 0.0) "+${fmt2(value)}" else fmt2(value)

    /** Formats a probability `0..1` as an integer percentage `0..100`. */
    fun fmtPct(prob: Double): String = (prob.coerceIn(0.0, 1.0) * 100.0).roundToLong().toString()
}
