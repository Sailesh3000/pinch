package com.expensetracker.ads

/**
 * Extras that cost one rewarded ad per open. Core features (incl. CSV export)
 * are never gated.
 */
enum class RewardFeature(val title: String, val pitch: String) {
    WRAPPED(
        title = "Money Wrapped",
        pitch = "Your year in money as a story: your money personality, #1 place, biggest splurge and more.",
    ),
    THEMES(
        title = "Your categories",
        pitch = "Create your own categories, and pick colours and icons for every category.",
    ),
}
