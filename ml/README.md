# SpadeWise ML — Rule-Conditioned Policy + Value Trainer

This directory contains the self-contained Kaggle Free Tier training pipeline for SpadeWise's compact, rule-conditioned Call Bridge / Call Break neural network (`RuleConditionedNet`).

## Files

- `spadewise_kaggle_trainer.ipynb`: Complete PyTorch training, self-play, multi-rule evaluation, and `Int8` Kotlin weight export notebook.

## Model & Feature Contract (1:1 with `:tutor`)

- **Input (`128` floats)**:
  - `[0..15]`: 16 `RuleSet` features (`playerCount / 6.0`, `handSize / 26.0`, `mustFollowSuit`, `mustTrumpWhenVoid`, `mustBeatCurrentWinner`, `underTolerance / 3.0`, `overTolerance / 3.0`, 4-way `scoringMode` one-hot, `minCall / 13.0`, `maxCall / 13.0`, `isClockwise`, `removedCardsExposed`, `redealWeakHand`).
  - `[16..67]`: 52-card viewer hand binary mask (`card_id = suit * 13 + rank`, `0=Clubs, 1=Diamonds, 2=Hearts, 3=Spades`, `0=2..12=Ace`).
  - `[68..119]`: 52-card played cards binary mask.
  - `[120..127]`: 8 round/trick state features (`phaseIsPlaying`, `tricksWon / max(1, handSize)`, `myCall / max(1, handSize)`, `currentTrickPlays / playerCount`, `leadSuitOrd / 3.0` or `0.0`, `hasLeadSuit`, `spadesRemainingInHand / 13.0`, `seatPositionNorm`).
- **Architecture**: `Linear(128, 192) -> ReLU -> Linear(192, 192) -> ReLU -> (Policy Linear(192, 52), Value Linear(192, 14))`.
- **Export**: Per-row symmetric `Int8` quantized weights (`ByteArray` `W1/W2/WP/WV` + per-row `FloatArray` scales `S1/S2/SP/SV` + `FloatArray` biases `B1/B2/BP/BV`) with `IS_TRAINED = true` (~78 KB total payload, `< 0.2ms` pure-Kotlin inference on Android and WebAssembly).

## Running on Kaggle Free Tier (T4 / P100 GPU)

1. Upload `ml/spadewise_kaggle_trainer.ipynb` to Kaggle Notebooks.
2. Enable **Accelerator: GPU T4 x2** (or **P100**). No internet access or `pip install` is required.
3. Click **Run All**. Checkpoints are saved atomically to `/kaggle/working/checkpoints/latest.pt` every 15 minutes and `best.pt` whenever evaluation improves.
4. Training stops cleanly at `MAX_SESSION_HOURS = 10.5` (well before Kaggle's 12-hour VM limit) and exports `/kaggle/working/RuleConditionedNetWeights.kt`.

## Multi-Session Auto-Resume

To continue training beyond a single 12-hour Kaggle session:

1. Save the finished Kaggle notebook version (so its `/kaggle/working/checkpoints/` output is preserved).
2. In a new run, attach the previous notebook's Output via **Add Input -> Your Work -> Notebook Output**.
3. Click **Run All**. Cell 4 automatically detects `/kaggle/input/**/latest.pt` and restores the exact step, optimizer state, cosine LR scheduler, best eval score, episode count, and RNG states.

## Deploying Weights to SpadeWise

Download `/kaggle/working/RuleConditionedNetWeights.kt` from the Kaggle Output tab and copy it to:

```text
tutor/src/main/java/com/spadewise/tutor/RuleConditionedNetWeights.kt
```

Then run `./gradlew :tutor:test` to verify the updated weights against the tutor test suite.
