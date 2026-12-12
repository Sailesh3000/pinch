package com.expensetracker.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import com.expensetracker.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Loads and shows a single rewarded ad on demand. The ad is only ever shown
 * after the user taps "Watch ad", never automatically.
 */
@Singleton
class RewardedAdLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val consentManager: AdsConsentManager,
) {
    private var cached: RewardedAd? = null
    private var loading = false

    /** Warms up an ad so the tap-to-watch delay is short. No-op without consent. */
    fun preload() {
        if (cached != null || loading || !consentManager.canRequestAds.value) return
        loading = true
        RewardedAd.load(
            context,
            BuildConfig.REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    cached = ad
                    loading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Rewarded load failed ${error.code}: ${error.message}")
                    loading = false
                }
            },
        )
    }

    /**
     * Shows the ad if one is ready. [onRewarded] fires when the user earns the
     * reward; [onFinished] fires once afterwards with whether it was earned.
     * Returns false (and calls nothing) when no ad is available.
     */
    fun show(activity: Activity, onRewarded: () -> Unit, onFinished: (earned: Boolean) -> Unit): Boolean {
        val ad = cached ?: return false
        cached = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                onFinished(earned)
                preload()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                Log.w(TAG, "Rewarded show failed ${error.code}: ${error.message}")
                onFinished(earned)
                preload()
            }
        }
        ad.show(activity) {
            earned = true
            onRewarded()
        }
        return true
    }

    /** Loads (if needed) then shows; reports [onUnavailable] when nothing could be loaded. */
    fun loadAndShow(
        activity: Activity,
        onRewarded: () -> Unit,
        onFinished: (earned: Boolean) -> Unit,
        onUnavailable: () -> Unit,
    ) {
        if (show(activity, onRewarded, onFinished)) return
        if (!consentManager.canRequestAds.value) {
            onUnavailable()
            return
        }
        RewardedAd.load(
            context,
            BuildConfig.REWARDED_AD_UNIT_ID,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    cached = ad
                    if (!show(activity, onRewarded, onFinished)) onUnavailable()
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    Log.w(TAG, "Rewarded load failed ${error.code}: ${error.message}")
                    onUnavailable()
                }
            },
        )
    }

    private companion object {
        const val TAG = "RewardedAdLoader"
    }
}
