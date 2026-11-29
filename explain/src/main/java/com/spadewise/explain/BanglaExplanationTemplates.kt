package com.spadewise.explain

import com.spadewise.tutor.BotPolicy

/**
 * Natural, plain-language Bangla (বাংলা) explanation templates for [TemplateCatalog].
 */
internal object BanglaExplanationTemplates {
    val BN: TemplateBundle = TemplateBundle(
        bidHeadline = "{call} কল করুন · গড়ে {ev} পয়েন্ট (~{expTricks} হাত)",
        playHeadlineGuaranteed = "{card} খেলুন — এই হাত নিশ্চিত জিতবেন (গড় {ev} পয়েন্ট)",
        playHeadlineProbable = "{card} খেলুন — জেতার সুযোগ {winPct}% (গড় {ev} পয়েন্ট)",
        playHeadlineSave = "{card} খেলুন — বড় কার্ড বাঁচিয়ে রাখুন (গড় {ev} পয়েন্ট)",
        guaranteedHeading = "নিশ্চিত বনাম সম্ভাব্য হাত",
        guaranteedSome = "আপনার {guaranteed}টি নিশ্চিত হাত আছে ({cards}), আর আরও প্রায় {probable}টি " +
            "হাত জেতার সম্ভাবনা আছে (মোট গড় {expTricks}টি)।",
        guaranteedNone = "এখনও কোনো হাত শতভাগ নিশ্চিত নয় (প্রতিপক্ষের হাতে ইস্কাবন তুরুপ থাকতে পারে); " +
            "গড়ে প্রায় {expTricks}টি হাত জিততে পারেন।",
        suitMathHeading = "রং-এর হিসাব ও বাকি কার্ড",
        suitMathBody = "আপনার হাতে {held}টি {suit} আছে, বাকি {opponents} জনের হাতে {remaining}টি — " +
            "P(কারো {suit} নেই) = {voidPct}% (ইস্কাবন কাটার ঝুঁকি {trumpPct}%)। " +
            "খেলা হয়েছে {played}টি, অজানা {unseen}টি।",
        suitMathRemovedNote = " খেলার বাইরে সরানো কার্ড: {removed}টি।",
        voidHeading = "কার হাতে কোন রং নেই",
        voidProvenItem = "{player}-এর হাতে {suit} নেই ({reason})",
        voidRiskItem = "{player}-এর হাতে {suit} না থাকার সম্ভাবনা {pct}%",
        voidNoneBody = "এখনও কারো রং শেষ হওয়া নিশ্চিত নয়; {suit} না থাকার সর্বোচ্চ সম্ভাবনা {pct}%।",
        turnOrderHeading = "আপনার অবস্থান ও সুবিধা",
        turnOrderBidFirst = "আপনি সবার আগে ({total} জনের মধ্যে ১ম) কল করছেন — " +
            "প্রথম চাল দেওয়ার সুবিধা আপনার হাতে।",
        turnOrderBidMiddle = "আপনি {pos} নম্বর অবস্থানে কল করছেন " +
            "(আগের {announced}টি কলের যোগফল {sumBids}, মোট হাত {handSize})।",
        turnOrderBidLast = "আপনি সবার শেষে ({total} জনের মধ্যে {pos} নম্বর) কল করছেন — " +
            "সবার কল দেখে হিসাব করে বলা যাচ্ছে (আগের মোট কল {sumBids}/{handSize})।",
        turnOrderPlayLead = "আপনি এই হাতের প্রথম চাল দিচ্ছেন — " +
            "আপনি রং ঠিক করতে পারবেন ও প্রতিপক্ষের তুরুপ যাচাই করতে পারবেন।",
        turnOrderPlayMiddle = "আপনি {pos} নম্বর চাল দিচ্ছেন (মোট {total} জন) — " +
            "আপনার পরের খেলোয়াড় বড় কার্ড বা ইস্কাবন দিতে পারে।",
        turnOrderPlayLast = "আপনি সবার শেষের চাল দিচ্ছেন — " +
            "টেবিলের সব কার্ড দেখে কম কার্ডে জিততে বা নিরাপদে ছাড়তে পারবেন।",
        callEvHeading = "কল তুলনা",
        callEvSummary = "{call} কল করলে গড় স্কোর {ev} পয়েন্ট " +
            "(সফল {makePct}%, কম হলে ফেল {underPct}%, বেশি হলে ফেল {overPct}%)। " +
            "আশেপাশের কল: {neighbours}।",
        callProgressSummary = "আপনার কল {call}: জিতেছেন {won}টি, আর দরকার {needed}টি, " +
            "অতিরিক্ত নিরাপদ সীমা {headroom}টি (বাকি {remaining} হাত)। কল তুলনা: {neighbours}।",
        candidatesHeading = "সেরা ৩টি কার্ডের তুলনা",
        opponentHeading = "প্রতিপক্ষের খেলার ধরন",
        opponentFirstRound = "১ম রাউন্ড: প্রতিপক্ষদের ভারসাম্যপূর্ণ, আক্রমণাত্মক ও সতর্ক খেলার " +
            "মিশ্রণ ধরে হিসাব করা হয়েছে।",
        opponentProfileLine = "{player}: {policy} ({rounds} রাউন্ড, কল প্রবণতা {bias}, ফেল {bustPct}%)",
        policyLabels = mapOf(
            BotPolicy.OPTIMAL to "ভারসাম্যপূর্ণ খেলোয়াড়",
            BotPolicy.GREEDY to "বেশি কল করা খেলোয়াড়",
            BotPolicy.CAUTIOUS to "সতর্ক খেলোয়াড়",
            BotPolicy.NOISY to "অনিশ্চিত খেলোয়াড়",
        ),
    )

    fun suitNameBn(suit: com.spadewise.engine.Suit): String = when (suit) {
        com.spadewise.engine.Suit.SPADES -> "ইস্কাবন (♠)"
        com.spadewise.engine.Suit.HEARTS -> "হরতন (♥)"
        com.spadewise.engine.Suit.DIAMONDS -> "রুইতন (♦)"
        com.spadewise.engine.Suit.CLUBS -> "চিড়িতন (♣)"
    }
}
