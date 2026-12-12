package com.expensetracker.ads

/**
 * Extras that cost one rewarded ad per open. Core features (incl. CSV export)
 * are never gated.
 */
enum class RewardFeature(val title: String, val pitch: String) {
    WRAPPED(
        title = "Money Wrapped",
        pitch = "Your year in money: total spent, top merchants, top categories and your biggest month.",
    ),
    THEMES(
        title = "Category themes",
        pitch = "Pick your own colours and icons for every category.",
    ),
}
