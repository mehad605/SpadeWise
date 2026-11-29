package com.spadewise.explain

import com.spadewise.tutor.CallEvaluation
import com.spadewise.tutor.CallInsight
import com.spadewise.tutor.CallProgressContext
import com.spadewise.tutor.PlayInsight

/**
 * Plain-language takeaway & compact tip builders used by [ExplanationBuilder] so casual
 * players understand every call and card choice in 2 seconds across EN, BN, and ES.
 */
internal object SimpleReasonFormatter {

    fun simpleCallReason(insight: CallInsight, chosenEval: CallEvaluation, locale: ExplanationLocale): String {
        val makePct = TemplateCatalog.fmtPct(chosenEval.makeProbability)
        val exp1 = TemplateCatalog.fmt1(insight.expectedTricks)
        val g = insight.guaranteedTricks
        val gCards = insight.guaranteedCards.joinToString(", ") { it.shortLabel }
        return when (locale) {
            ExplanationLocale.BN -> if (g > 0) {
                "আপনার হাতে ${g}টি নিশ্চিত কার্ড ($gCards) আছে এবং গড়ে প্রায় $exp1 হাত জেতার সম্ভাবনা। " +
                    "${insight.recommendedCall} কল করলে সফল হওয়ার সুযোগ $makePct%।"
            } else {
                "এই হাতে গড়ে প্রায় $exp1 হাত জেতার ভালো সুযোগ আছে। " +
                    "${insight.recommendedCall} কল সবচেয়ে নিরাপদ ও লাভজনক ($makePct% সফলতার সম্ভাবনা)।"
            }
            ExplanationLocale.ES ->
                "Con ~$exp1 bazas esperadas, cantar ${insight.recommendedCall} " +
                    "ofrece el mejor equilibrio ($makePct% de éxito)."
            ExplanationLocale.EN -> if (g > 0) {
                val noun = if (g == 1) "sure winner" else "sure winners"
                "You hold $g $noun ($gCards) and expect about $exp1 tricks overall. " +
                    "Calling ${insight.recommendedCall} gives a $makePct% chance to make your call safely."
            } else {
                "Your hand averages about $exp1 tricks. Calling ${insight.recommendedCall} balances reward " +
                    "and safety with a $makePct% chance to succeed."
            }
        }
    }

    fun playBadge(insight: PlayInsight, winPct: String, locale: ExplanationLocale): String = when {
        insight.isRecommendedWinGuaranteed -> when (locale) {
            ExplanationLocale.BN -> "নিশ্চিত জয়"
            ExplanationLocale.ES -> "Baza asegurada"
            ExplanationLocale.EN -> "Guaranteed win"
        }
        insight.recommendedWinProbability < 0.25 -> when (locale) {
            ExplanationLocale.BN -> "কার্ড বাঁচান"
            ExplanationLocale.ES -> "Guardar fuerza"
            ExplanationLocale.EN -> "Smart save"
        }
        else -> when (locale) {
            ExplanationLocale.BN -> "$winPct% জয়ের সুযোগ"
            ExplanationLocale.ES -> "$winPct% de ganar"
            ExplanationLocale.EN -> "$winPct% win chance"
        }
    }

    fun simplePlayReason(insight: PlayInsight, cardLabel: String, winPct: String, locale: ExplanationLocale): String {
        val core = playCoreSentence(insight, cardLabel, winPct, locale)
        val progress = callProgressSentence(insight.callContext, locale)
        return "$core $progress"
    }

    fun compactPlayTip(insight: PlayInsight, cardLabel: String, winPct: String, locale: ExplanationLocale): String =
        when {
            insight.isRecommendedWinGuaranteed -> when (locale) {
                ExplanationLocale.BN -> "কোচ পরামর্শ: $cardLabel খেলুন — নিশ্চিত জয়"
                ExplanationLocale.ES -> "Consejo: Jugar $cardLabel — baza asegurada"
                ExplanationLocale.EN -> "Coach tip: Play $cardLabel — guaranteed win"
            }
            insight.recommendedWinProbability < 0.25 -> when (locale) {
                ExplanationLocale.BN -> "কোচ পরামর্শ: $cardLabel খেলুন — বড় কার্ড বাঁচান"
                ExplanationLocale.ES -> "Consejo: Jugar $cardLabel — guarda fuerza"
                ExplanationLocale.EN -> "Coach tip: Play $cardLabel — save stronger cards"
            }
            else -> when (locale) {
                ExplanationLocale.BN -> "কোচ পরামর্শ: $cardLabel খেলুন — $winPct% জয়ের সুযোগ"
                ExplanationLocale.ES -> "Consejo: Jugar $cardLabel — $winPct% de ganar"
                ExplanationLocale.EN -> "Coach tip: Play $cardLabel — $winPct% win chance"
            }
        }

    private fun playCoreSentence(
        insight: PlayInsight,
        cardLabel: String,
        winPct: String,
        locale: ExplanationLocale,
    ): String = when {
        insight.isRecommendedWinGuaranteed -> localized(
            locale,
            en = "$cardLabel is guaranteed to take this trick with no way for rivals to beat it.",
            bn = "$cardLabel এই হাত নিশ্চিত জিতবে, কোনো প্রতিপক্ষ এটি কাটতে পারবে না।",
            es = "$cardLabel gana esta baza con seguridad.",
        )
        insight.recommendedWinProbability >= 0.55 -> localized(
            locale,
            en = "$cardLabel has a strong $winPct% chance to win this trick.",
            bn = "$cardLabel খেললে এই হাত জেতার দারুণ ($winPct%) সুযোগ আছে।",
            es = "$cardLabel tiene un $winPct% de probabilidad de ganar la baza.",
        )
        insight.recommendedWinProbability < 0.25 -> localized(
            locale,
            en = "This trick is tough to win, so $cardLabel saves your stronger cards for later.",
            bn = "এই হাত জেতা কঠিন, তাই $cardLabel ছেড়ে পরের হাতের জন্য বড় কার্ড বাঁচিয়ে রাখুন।",
            es = "Es mejor soltar $cardLabel y guardar tus cartas fuertes para después.",
        )
        else -> localized(
            locale,
            en = "$cardLabel gives the best balance of winning now ($winPct%) and staying safe.",
            bn = "$cardLabel এখনকার পরিস্থিতিতে সবচেয়ে ভালো ভারসাম্য দেয় ($winPct% জয়ের সুযোগ)।",
            es = "$cardLabel ofrece el mejor equilibrio ($winPct% de ganar).",
        )
    }

    private fun callProgressSentence(ctx: CallProgressContext, locale: ExplanationLocale): String = when {
        ctx.tricksNeededToMake > 0 -> localized(
            locale,
            en = "You need ${ctx.tricksNeededToMake} more to make your call of ${ctx.myCall}.",
            bn = "কল পূরণ করতে আপনার আরও ${ctx.tricksNeededToMake}টি হাত দরকার।",
            es = "Te faltan ${ctx.tricksNeededToMake} bazas para cumplir tu canto.",
        )
        ctx.overtrickHeadroom == 0 -> localized(
            locale,
            en = "You're at your extra-trick limit — avoid winning another trick.",
            bn = "আপনি সর্বোচ্চ সীমায় আছেন — অতিরিক্ত হাত এড়াতে সতর্ক থাকুন।",
            es = "Estás en tu límite máximo: evita ganar bazas extra.",
        )
        else -> localized(
            locale,
            en = "Your call is already safe with ${ctx.overtrickHeadroom} extra headroom left.",
            bn = "আপনার কল ইতোমধ্যে পূরণ হয়েছে, আরও ${ctx.overtrickHeadroom}টি নিরাপদে জিততে পারবেন।",
            es = "Ya cumpliste tu canto con ${ctx.overtrickHeadroom} de margen.",
        )
    }

    private fun localized(locale: ExplanationLocale, en: String, bn: String, es: String): String = when (locale) {
        ExplanationLocale.BN -> bn
        ExplanationLocale.ES -> es
        ExplanationLocale.EN -> en
    }
}
