package com.spadewise.app

import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLocale

/**
 * Full bilingual UI string bundle (English + natural Bangla) for zero-jargon HCI clarity.
 */
data class UiStrings(
    val appTitle: String,
    val appSubtitle: String,
    val dealAndPlay: String,
    val glossary: String,
    val deckStyle: String,
    val learningModeTitle: String,
    val modePlay: String,
    val modeCoach: String,
    val modeQuiz: String,
    val modePlayDesc: String,
    val modeCoachDesc: String,
    val modeQuizDesc: String,
    val gameSetupTitle: String,
    val presetClassic: String,
    val presetQuick: String,
    val presetStrict: String,
    val customizeRulesShow: String,
    val customizeRulesHide: String,
    val seatsAndRoles: String,
    val rulesAndScoring: String,
    val displayAndAccess: String,
    val seatPrefix: String,
    val roleHuman: String,
    val roleBot: String,
    val roleTutor: String,
    val playersLabel: String,
    val cardsEachUnit: String,
    val removedUnit: String,
    val directionCw: String,
    val directionCcw: String,
    val openingLeader: String,
    val cycleBtn: String,
    val minCallLabel: String,
    val underTolLabel: String,
    val overTolLabel: String,
    val matchLengthLabel: String,
    val scoringLabel: String,
    val followSuitTitle: String,
    val followSuitSub: String,
    val trumpVoidTitle: String,
    val trumpVoidSub: String,
    val mustBeatTitle: String,
    val mustBeatSub: String,
    val redealTitle: String,
    val redealSub: String,
    val fourColorTitle: String,
    val fourColorSub: String,
    val reduceMotionTitle: String,
    val reduceMotionSub: String,
    val languageTitle: String,
    val recentMatches: String,
    val wonLabel: String,
    val finishedLabel: String,
    val setupBtn: String,
    val whyBtn: String,
    val scoresBtn: String,
    val optionsTitle: String,
    val closeBtn: String,
    val backBtn: String,
    val myControlPrefix: String,
    val roundLabel: String,
    val trickLabel: String,
    val outOfPlayPrefix: String,
    val toCallPrompt: String,
    val leadsTrickPrompt: String,
    val roundCompletePrompt: String,
    val matchCompletePrompt: String,
    val chooseCallPrompt: String,
    val tutorSuggestsPrefix: String,
    val letTutorCall: String,
    val advanceBotCall: String,
    val letTutorPlay: String,
    val advanceBotPlay: String,
    val nextRoundBtn: String,
    val reviewBtn: String,
    val postGameReviewTitle: String,
    val newMatchBtn: String,
    val scoreboardTitle: String,
    val callWord: String,
    val wonWord: String,
    val scoreWord: String,
    val totalWord: String,
    val quizMatched: String,
    val quizPreferred: String,
    val confirmMoveBtn: String,
    val tutorSheetTitle: String,
    val tutorEmptyHint: String,
    val quickTakeaway: String,
    val bestCardsHeading: String,
    val compareCallsHeading: String,
    val showMathBtn: String,
    val hideMathBtn: String,
    val colCard: String,
    val colAvgScore: String,
    val colDiff: String,
    val colWinChance: String,
    val colCall: String,
    val colMakeChance: String,
    val tagYours: String,
    val tagBest: String,
    val sureLabel: String,
    val filterAll: String,
    val filterBlunders: String,
    val filterSlips: String,
    val reviewEmpty: String,
    val hideWhyBtn: String,
    val examplePrefix: String,
    val movesStat: String,
    val mistakesStat: String,
    val ptsCostStat: String,
    val waitingBid: String,
    val tapForWhyHint: String,
    val toggleOn: String = "ON",
    val toggleOff: String = "OFF",
    val useBengaliDigits: Boolean = false,
    val explanationLevelTitle: String = "Explanation depth",
    val levelQuick: String = "Quick",
    val levelExplainNew: String = "Explain New",
    val levelTableMath: String = "Table Math",
    val cheatCardBtn: String = "Table Cheat Card",
    val workedExampleBtn: String = "Why Ace of Hearts is 1 in 52",
    val hideWorkedExampleBtn: String = "Hide 1 in 52 example",
    val editRulesBtn: String = "Edit Rules",
    val reshuffleBtn: String = "Reshuffle Remaining",
    val redealBtn: String = "Redeal Round",
    val rulesChangedTitle: String = "Rules changed",
    val adviceUpdatedBadge: String = "Advice updated",
    val pendingRulesNotice: String = "Rule update queued",
    val skipBtn: String = "Skip",
    val applyRulesBtn: String = "Apply Rules",
    val cancelBtn: String = "Cancel",
    val confirmBtn: String = "Confirm",
    val impactScoreLabel: String = "Cumulative score",
    val impactTricksLabel: String = "Tricks won this round",
    val impactBidsLabel: String = "Bids / Calls",
    val impactTurnLabel: String = "Current turn",
    val lastTrickTitle: String = "Last trick result",
    val stepTapHint: String = "Tap any step to highlight its cards on the table.",
    val maxCallLabel: String = "Maximum call",
    val exposeRemovedTitle: String = "Show set-aside cards",
    val exposeRemovedSub: String = "Display any undealt cards beside the table.",
    val deckActionsTitle: String = "Mid-round deck",
    val conflictsHeading: String = "Resolve rule conflicts",
    val quizSidePanelHiddenHint: String =
        "Quiz Mode active — pick your call or card first. Coach reveals its comparison right after your move.",
    val hideCoachBtn: String = "Hide Coach",
    val showCoachBtn: String = "Show Coach",
    val menuBtn: String = "Menu",
    val aiStrengthTitle: String = "Opponent strength",
    val aiCasual: String = "Casual",
    val aiClub: String = "Club",
    val aiStrong: String = "Strong",
) {
    /** Converts ASCII numerals to Bengali numerals (`০-৯`) while keeping card labels like `8♠` / `10♣` intact. */
    fun digits(text: String): String {
        if (!useBengaliDigits) return text
        val suitSymbols = "♠♥♦♣"
        val sb = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            if (ch in '0'..'9') {
                var end = i
                while (end < text.length && text[end] in '0'..'9') end++
                val isCardRank = end < text.length && text[end] in suitSymbols
                for (j in i until end) {
                    val d = text[j]
                    sb.append(if (isCardRank) d else ('০'.code + (d.code - '0'.code)).toChar())
                }
                i = end
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    fun roleLabel(mode: SeatControlMode): String = when (mode) {
        SeatControlMode.HUMAN -> roleHuman
        SeatControlMode.AI_OPPONENT -> roleBot
        SeatControlMode.TUTOR_PLAYS -> roleTutor
    }

    fun learningLabel(mode: LearningMode): String = when (mode) {
        LearningMode.PLAY -> modePlay
        LearningMode.COACH -> modeCoach
        LearningMode.QUIZ -> modeQuiz
    }

    fun learningDesc(mode: LearningMode): String = when (mode) {
        LearningMode.PLAY -> modePlayDesc
        LearningMode.COACH -> modeCoachDesc
        LearningMode.QUIZ -> modeQuizDesc
    }

    fun aiDifficultyLabel(difficulty: AiDifficulty): String = when (difficulty) {
        AiDifficulty.CASUAL -> aiCasual
        AiDifficulty.CLUB -> aiClub
        AiDifficulty.STRONG -> aiStrong
    }

    fun reviewFilterLabel(filter: ReviewFilter): String = when (filter) {
        ReviewFilter.ALL -> filterAll
        ReviewFilter.BLUNDERS -> filterBlunders
        ReviewFilter.INACCURACIES -> filterSlips
    }

    fun ruleSummary(rules: RuleSet, locale: ExplanationLocale): String {
        val bn = locale == ExplanationLocale.BN
        val len = when (val end = rules.gameEndCondition) {
            is GameEndCondition.BestOfRounds -> if (bn) {
                "${end.totalRounds} রাউন্ড"
            } else if (end.totalRounds == 1) {
                "1 Round"
            } else {
                "${end.totalRounds} Rounds"
            }
            is GameEndCondition.FirstToPoints ->
                if (bn) "${end.targetPoints.toInt()} পয়েন্টে জয়" else "First to ${end.targetPoints.toInt()}"
        }
        val tol = if (rules.overTolerance == 0) {
            if (bn) "সঠিক কল" else "Exact Call"
        } else {
            if (bn) "+${rules.overTolerance} সীমা" else "+${rules.overTolerance} Extra Limit"
        }
        val raw = if (bn) {
            "${rules.playerCount} জন | $len | $tol"
        } else {
            "${rules.playerCount} Players | $len | $tol"
        }
        return digits(raw)
    }
}

/** Provides localized [UiStrings] for English and Bangla (with Spanish falling back cleanly). */
object UiStringsCatalog {
    fun forLocale(locale: ExplanationLocale): UiStrings = when (locale) {
        ExplanationLocale.BN -> UI_STRINGS_BN
        else -> EN
    }

    private val EN = UiStrings(
        appTitle = "Call Bridge Tutor",
        appSubtitle = "Learn smarter calls & card play with instant coaching",
        dealAndPlay = "Deal & Play",
        glossary = "Guide",
        deckStyle = "Deck style",
        learningModeTitle = "Learning mode",
        modePlay = "Free Play",
        modeCoach = "Coach Hints",
        modeQuiz = "Quiz Me",
        modePlayDesc = "Play on your own and tap Why? any time you want advice.",
        modeCoachDesc = "Highlights the best call and card with a simple explanation.",
        modeQuizDesc = "Pick your move first, then see how it compares to the Tutor.",
        gameSetupTitle = "Match setup",
        presetClassic = "Classic 4P",
        presetQuick = "Quick 3 Rd",
        presetStrict = "Strict Exact",
        customizeRulesShow = "Customize seats & rules +",
        customizeRulesHide = "Hide custom settings -",
        seatsAndRoles = "Players & seats",
        rulesAndScoring = "Rules & scoring",
        displayAndAccess = "Display & comfort",
        seatPrefix = "Seat",
        roleHuman = "You",
        roleBot = "Bot",
        roleTutor = "Tutor",
        playersLabel = "Players",
        cardsEachUnit = "cards each",
        removedUnit = "set aside",
        directionCw = "Clockwise",
        directionCcw = "Anticlockwise",
        openingLeader = "First to lead",
        cycleBtn = "Change",
        minCallLabel = "Minimum call",
        underTolLabel = "Short-trick grace (0..3)",
        overTolLabel = "Extra-trick limit (0..3)",
        matchLengthLabel = "Match length",
        scoringLabel = "Scoring style",
        followSuitTitle = "Follow led suit",
        followSuitSub = "Play the same suit if you hold it.",
        trumpVoidTitle = "Trump with Spades when out",
        trumpVoidSub = "Must play a Spade if you have none of the led suit.",
        mustBeatTitle = "Must beat current winner",
        mustBeatSub = "Play a higher legal card whenever you can.",
        redealTitle = "Redeal weak hands",
        redealSub = "Redeal if someone gets zero Spades or zero face cards.",
        fourColorTitle = "4-colour deck",
        fourColorSub = "Separate suit colours for faster card scanning.",
        reduceMotionTitle = "Reduce motion",
        reduceMotionSub = "Keep animations minimal and freeze shimmer.",
        languageTitle = "Language / ভাষা",
        recentMatches = "Recent matches",
        wonLabel = "Won",
        finishedLabel = "Finished",
        setupBtn = "Setup",
        whyBtn = "Why?",
        scoresBtn = "Scores",
        optionsTitle = "Table options",
        closeBtn = "Done",
        backBtn = "Back",
        myControlPrefix = "Play",
        roundLabel = "Round",
        trickLabel = "Trick",
        outOfPlayPrefix = "Set aside",
        toCallPrompt = "to call",
        leadsTrickPrompt = "leads trick",
        roundCompletePrompt = "Round complete",
        matchCompletePrompt = "Match complete",
        chooseCallPrompt = "Pick your call",
        tutorSuggestsPrefix = "Suggested",
        letTutorCall = "Let Tutor Call",
        advanceBotCall = "Next Bot Call",
        letTutorPlay = "Let Tutor Play",
        advanceBotPlay = "Next Bot Card",
        nextRoundBtn = "Next Round",
        reviewBtn = "Review",
        postGameReviewTitle = "Match Review",
        newMatchBtn = "New Match",
        scoreboardTitle = "Scoreboard",
        callWord = "Call",
        wonWord = "Won",
        scoreWord = "Score",
        totalWord = "Total",
        quizMatched = "Spot on! You matched the Tutor",
        quizPreferred = "Tutor preferred",
        confirmMoveBtn = "Play my move",
        tutorSheetTitle = "Why this move?",
        tutorEmptyHint = "Tap Why? on your turn for a clear explanation.",
        quickTakeaway = "Simple takeaway",
        bestCardsHeading = "Best cards to play",
        compareCallsHeading = "Compare calls",
        showMathBtn = "Show detailed math & odds +",
        hideMathBtn = "Hide detailed math -",
        colCard = "Card",
        colAvgScore = "Avg pts",
        colDiff = "Diff",
        colWinChance = "Win",
        colCall = "Call",
        colMakeChance = "Make %",
        tagYours = "yours",
        tagBest = "best",
        sureLabel = "Sure",
        filterAll = "All",
        filterBlunders = "Big mistakes",
        filterSlips = "Small slips",
        reviewEmpty = "No moves in this category — nice playing!",
        hideWhyBtn = "Hide",
        examplePrefix = "Example",
        movesStat = "Moves",
        mistakesStat = "Mistakes",
        ptsCostStat = "Pts cost",
        waitingBid = "—",
        tapForWhyHint = "Why? >",
    )
}
