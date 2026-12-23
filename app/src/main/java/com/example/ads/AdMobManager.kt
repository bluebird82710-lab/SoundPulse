package com.example.ads

import android.app.Activity
import android.content.Context
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface InterstitialState {
    data object Idle : InterstitialState
    data object Loading : InterstitialState
    data object Ready : InterstitialState
    data object Showing : InterstitialState
    data class Failed(val message: String) : InterstitialState
}

/**
 * Manages real Google Mobile Ads initialization and interstitial ad preloading/display
 * for the 30-minute listening session break.
 */
object AdMobManager {

    @Volatile
    private var initialized = false
    private var interstitialAd: InterstitialAd? = null

    private val _interstitialState = MutableStateFlow<InterstitialState>(InterstitialState.Idle)
    val interstitialState: StateFlow<InterstitialState> = _interstitialState.asStateFlow()

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        if (initialized) {
            if (interstitialAd == null && _interstitialState.value !is InterstitialState.Loading) {
                loadInterstitial(appContext)
            }
            return
        }
        initialized = true
        _interstitialState.value = InterstitialState.Loading
        runCatching {
            MobileAds.initialize(appContext) {
                loadInterstitial(appContext)
            }
        }.onFailure { err ->
            initialized = false
            _interstitialState.value = InterstitialState.Failed(
                err.localizedMessage ?: "Ad SDK failed to initialize"
            )
        }
    }

    fun loadInterstitial(context: Context) {
        if (_interstitialState.value is InterstitialState.Loading || interstitialAd != null) return
        val appContext = context.applicationContext
        val adUnitId = appContext.getString(R.string.admob_interstitial_unit_id)
        _interstitialState.value = InterstitialState.Loading

        InterstitialAd.load(
            appContext,
            adUnitId,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    _interstitialState.value = InterstitialState.Ready
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                    _interstitialState.value = InterstitialState.Failed(error.message)
                }
            }
        )
    }

    /**
     * Shows the preloaded interstitial if available.
     * Returns true if a real Google Mobile Ads interstitial is now showing, false otherwise
     * (so callers can fall back to the dialog or reload).
     */
    fun showInterstitialIfReady(
        activity: Activity,
        onFinished: () -> Unit
    ): Boolean {
        val ad = interstitialAd ?: run {
            loadInterstitial(activity)
            return false
        }

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdShowedFullScreenContent() {
                _interstitialState.value = InterstitialState.Showing
            }

            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
                _interstitialState.value = InterstitialState.Idle
                loadInterstitial(activity)
                onFinished()
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitialAd = null
                _interstitialState.value = InterstitialState.Failed(error.message)
                loadInterstitial(activity)
                onFinished()
            }
        }

        ad.show(activity)
        return true
    }
}
