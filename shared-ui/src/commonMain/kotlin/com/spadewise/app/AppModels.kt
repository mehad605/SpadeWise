package com.spadewise.app

import com.spadewise.engine.Card
import com.spadewise.engine.GameAction
import com.spadewise.engine.GameEndCondition
import com.spadewise.engine.GameState
import com.spadewise.engine.RuleChangePlan
import com.spadewise.engine.RuleConflictKind
import com.spadewise.engine.RuleDiffItem
import com.spadewise.engine.RuleRepairAction
import com.spadewise.engine.RuleSet
import com.spadewise.explain.ExplanationLevel
import com.spadewise.explain.ExplanationLocale
import com.spadewise.explain.FormattedExplanation
import com.spadewise.explain.LevelExplanation
import com.spadewise.skins.SkinRegistry
import com.spadewise.tutor.MoveReview
import com.spadewise.tutor.TutorInsight

/** Two distinct mid-round deck operations available from Table & Options menu. */
enum class DeckActionKind {
    RESHUFFLE_REMAINING,
    REDEAL_ROUND,
}

/** Visual mode for the pre-hand shuffle and deal animation overlay. */
enum class DealAnimationMode {
    FULL_DEAL,
    RESHUFFLE,
}

/** Dismissible banner summarizing mid-game rule changes, timing, and advice shifts. */
data class RuleChangeBannerState(
    val diffs: List<RuleDiffItem>,
    val adviceChanged: Boolean,
    val explanation: LevelExplanation,
)

/** Control mode assigned to each table seat (switchable mid-game). */
enum class SeatControlMode(val label: String) {
    HUMAN("Human"),
    AI_OPPONENT("AI Bot"),
    TUTOR_PLAYS("Tutor Plays"),
}

/** Interactive teaching mode for the user's seat. */
enum class LearningMode(val label: String) {
    PLAY("Play"),
    COACH("Coach Hints"),
    QUIZ("Quiz Mode"),
}

/** Selectable AI opponent strength for automated bot seats. */
enum class AiDifficulty {
    CASUAL,
    CLUB,
    STRONG,
}

/** One-tap preset rule configurations for effortless Setup onboarding. */
enum class GamePreset {
    CLASSIC_4P,
    QUICK_3RD,
    STRICT_EXACT,
    ;

    fun toRuleSet(): RuleSet = when (this) {
        CLASSIC_4P -> RuleSet()
        QUICK_3RD -> RuleSet(gameEndCondition = GameEndCondition.BestOfRounds(3))
        STRICT_EXACT -> RuleSet(overTolerance = 0, underTolerance = 0)
    }
}

/** Top-level navigation destination inside the single-activity MVI app. */
enum class AppScreen {
    SETUP,
    TABLE,
    REVIEW,
    GLOSSARY,
}

/** Comparison card displayed in Quiz Mode after the user decides first. */
data class QuizComparison(
    val userAction: GameAction,
    val tutorAction: GameAction,
    val matchedTutor: Boolean,
    val evLoss: Double,
    val explanation: FormattedExplanation,
)

/** Summary of a completed match persisted locally in DataStore. */
data class MatchRecord(
    val seed: Long,
    val playerCount: Int,
    val userSeat: Int,
    val userScore: Double,
    val wonMatch: Boolean,
    val roundsPlayed: Int,
)

/**
 * Single immutable unidirectional UI state (MVI).
 */
data class AppUiState(
    val screen: AppScreen = AppScreen.SETUP,
    val skinId: String = SkinRegistry.defaultSkin.id,
    val fourColorDeck: Boolean = false,
    val reduceMotion: Boolean = false,
    val locale: ExplanationLocale = ExplanationLocale.EN,
    val ruleSet: RuleSet = RuleSet(),
    val seed: Long = 20261128L,
    val playerNames: List<String> = DEFAULT_NAMES,
    val seatModes: List<SeatControlMode> = DEFAULT_MODES,
    val userSeatIndex: Int = 0,
    val learningMode: LearningMode = LearningMode.COACH,
    val aiDifficulty: AiDifficulty = AiDifficulty.CLUB,
    val gameState: GameState? = null,
    val initialMatchState: GameState? = null,
    val recordedActions: List<GameAction> = emptyList(),
    val selectedCard: Card? = null,
    val activeInsight: TutorInsight? = null,
    val activeExplanation: FormattedExplanation? = null,
    val tutorDrawerExpanded: Boolean = false,
    val showDetailedMath: Boolean = false,
    val showScoreboard: Boolean = false,
    val showTableMenu: Boolean = false,
    val showCustomizeRules: Boolean = false,
    val quizComparison: QuizComparison? = null,
    val reviewItems: List<MoveReview> = emptyList(),
    val reviewFilter: ReviewFilter = ReviewFilter.ALL,
    val expandedReviewStep: Int? = null,
    val matchHistory: List<MatchRecord> = emptyList(),
    val lastCallStampText: String? = null,
    val explanationLevel: ExplanationLevel = ExplanationLevel.QUICK,
    val highlightedStepCards: Set<Card> = emptySet(),
    val selectedMathStepIndex: Int? = null,
    val showCheatCard: Boolean = false,
    val showWorkedExample: Boolean = false,
    val activeTooltipTermId: String? = null,
    val lastTrickOutcome: LevelExplanation? = null,
    val showMidGameRulesEditor: Boolean = false,
    val midGameRuleDraft: RuleSet? = null,
    val midGameRulePlan: RuleChangePlan? = null,
    val ruleChangeBanner: RuleChangeBannerState? = null,
    val pendingDeckAction: DeckActionKind? = null,
    val isDealingAnimationActive: Boolean = false,
    val dealAnimationNonce: Int = 0,
    val dealAnimationMode: DealAnimationMode = DealAnimationMode.FULL_DEAL,
) {
    companion object {
        val DEFAULT_NAMES: List<String> = listOf("You", "North", "East", "West", "South", "Seat 6")
        val DEFAULT_NAMES_BN: List<String> = listOf("আপনি", "উত্তর", "পূর্ব", "পশ্চিম", "দক্ষিণ", "আসন ৬")
        val DEFAULT_MODES: List<SeatControlMode> = listOf(
            SeatControlMode.HUMAN,
            SeatControlMode.AI_OPPONENT,
            SeatControlMode.AI_OPPONENT,
            SeatControlMode.AI_OPPONENT,
            SeatControlMode.AI_OPPONENT,
            SeatControlMode.AI_OPPONENT,
        )
    }
}

/** Filter applied on the Post-Game Review list. */
enum class ReviewFilter(val label: String) {
    ALL("All moves"),
    BLUNDERS("Blunders"),
    INACCURACIES("Inaccuracies"),
}

/**
 * Sealed user/system intents driving [GameSessionController].
 */
sealed interface AppIntent {
    data class SelectSkin(val skinId: String) : AppIntent
    data class SetFourColorDeck(val enabled: Boolean) : AppIntent
    data class SetReduceMotion(val enabled: Boolean) : AppIntent
    data class SetLocale(val locale: ExplanationLocale) : AppIntent
    data class ApplyPreset(val preset: GamePreset) : AppIntent
    data object ToggleCustomizeRules : AppIntent
    data class UpdateRuleSet(val ruleSet: RuleSet) : AppIntent
    data class UpdateSeed(val seed: Long) : AppIntent
    data class UpdatePlayerName(val seatIndex: Int, val name: String) : AppIntent
    data class UpdateSeatMode(val seatIndex: Int, val mode: SeatControlMode) : AppIntent
    data class SelectUserSeat(val seatIndex: Int) : AppIntent
    data class SetLearningMode(val mode: LearningMode) : AppIntent
    data class SetAiDifficulty(val difficulty: AiDifficulty) : AppIntent
    data object StartMatch : AppIntent
    data class SubmitCall(val call: Int) : AppIntent
    data class TapHandCard(val card: Card) : AppIntent
    data object ConfirmQuizPlay : AppIntent
    data object DismissQuizComparison : AppIntent
    data object StepBotOrTutor : AppIntent
    data object ToggleTutorDrawer : AppIntent
    data object ToggleDetailedMath : AppIntent
    data object ToggleScoreboard : AppIntent
    data object ToggleTableMenu : AppIntent
    data object StartNextRound : AppIntent
    data object OpenReview : AppIntent
    data class SetReviewFilter(val filter: ReviewFilter) : AppIntent
    data class ToggleReviewDetail(val stepIndex: Int) : AppIntent
    data object OpenGlossary : AppIntent
    data object NavigateBack : AppIntent
    data object ReturnToSetup : AppIntent
    data class SetExplanationLevel(val level: ExplanationLevel) : AppIntent
    data class SelectMathStep(val stepIndex: Int?) : AppIntent
    data object ToggleCheatCard : AppIntent
    data object ToggleWorkedExample : AppIntent
    data class OpenGlossaryTooltip(val termId: String?) : AppIntent
    data object OpenMidGameRulesEditor : AppIntent
    data object CloseMidGameRulesEditor : AppIntent
    data class UpdateMidGameRuleDraft(val draft: RuleSet) : AppIntent
    data class ApplyMidGameRules(val repairChoices: Map<RuleConflictKind, RuleRepairAction> = emptyMap()) : AppIntent
    data object DismissRuleChangeBanner : AppIntent
    data class RequestDeckAction(val kind: DeckActionKind) : AppIntent
    data object CancelDeckAction : AppIntent
    data object ConfirmDeckAction : AppIntent
    data object CompleteDealAnimation : AppIntent
    data object SkipDealAnimation : AppIntent
}
