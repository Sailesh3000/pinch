package com.expensetracker.ui.rewards

import android.app.Activity
import androidx.lifecycle.ViewModel
import com.expensetracker.ads.RewardFeature
import com.expensetracker.ads.RewardedAdLoader
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@HiltViewModel
class RewardsViewModel @Inject constructor(
    private val adLoader: RewardedAdLoader,
) : ViewModel() {

    private val _loadingFeature = MutableStateFlow<RewardFeature?>(null)
    val loadingFeature: StateFlow<RewardFeature?> = _loadingFeature.asStateFlow()

    fun preload() = adLoader.preload()

    /**
     * Plays a rewarded ad and calls [onEarned] once the reward is earned
     * (i.e. the feature may open this time). If no ad can be served (offline,
     * no fill, no consent) the feature opens anyway: the user asked in good
     * faith, and blocking them on an empty ad inventory is worse than a
     * missed impression.
     */
    fun watchAdToOpen(activity: Activity, feature: RewardFeature, onEarned: () -> Unit) {
        if (_loadingFeature.value != null) return
        _loadingFeature.value = feature
        adLoader.loadAndShow(
            activity = activity,
            onRewarded = {},
            onFinished = { earned ->
                _loadingFeature.value = null
                if (earned) onEarned()
            },
            onUnavailable = {
                _loadingFeature.value = null
                onEarned()
            },
        )
    }
}
