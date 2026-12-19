package com.example.ads

import android.app.Activity
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.remote.AdsConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.unity3d.ads.IUnityAdsInitializationListener
import com.unity3d.ads.IUnityAdsLoadListener
import com.unity3d.ads.IUnityAdsShowListener
import com.unity3d.ads.UnityAds
import com.unity3d.ads.UnityAdsShowOptions

/**
 * All ads of the app live here and are shown only on the Ads screen. The Owner publishes the ad
 * codes in the Owner panel (adsConfig/main). AdMob is tried first, Unity Ads when AdMob has no ad
 * (or the other way round if the Owner chose Unity).
 */
object AdsManager {
    // Google's own test ad units: used while the Owner has not published real codes yet
    private const val TEST_INTERSTITIAL = "ca-app-pub-3940256099942544/1033173712"
    private const val TEST_REWARDED = "ca-app-pub-3940256099942544/5224354917"
    private const val TEST_BANNER = "ca-app-pub-3940256099942544/6300978111"

    /** The reason of the last ad that did not load, shown to the user to find the problem. */
    var lastError: String = ""
        private set

    private var admobStarted = false
    private var unityStarted = false

    // Consent (Google's UMP): people in Europe and the UK get a question first. Ads load only when allowed.
    private var consentAsked = false

    /** True when Google's consent rules allow ads for this person. */
    fun adsAllowed(context: Context): Boolean = runCatching {
        com.google.android.ump.UserMessagingPlatform.getConsentInformation(context.applicationContext).canRequestAds()
    }.getOrDefault(false)

    /** Asks for consent once per run (a form shows only where the law needs it), then starts the ads. */
    private fun withConsent(activity: Activity, then: () -> Unit) {
        val info = com.google.android.ump.UserMessagingPlatform.getConsentInformation(activity)
        if (consentAsked) return then()
        consentAsked = true
        val params = com.google.android.ump.ConsentRequestParameters.Builder().build()
        info.requestConsentInfoUpdate(activity, params, {
            com.google.android.ump.UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { then() }
        }, { then() })
    }

    /** True where the person must be able to change the ad choice again (shown as a Settings row). */
    fun privacyOptionsRequired(context: Context): Boolean = runCatching {
        com.google.android.ump.UserMessagingPlatform.getConsentInformation(context.applicationContext)
            .privacyOptionsRequirementStatus == com.google.android.ump.ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }.getOrDefault(false)

    fun showPrivacyOptions(activity: Activity) {
        com.google.android.ump.UserMessagingPlatform.showPrivacyOptionsForm(activity) {}
    }

    fun start(context: Context, config: AdsConfig) {
        if (!config.enabled) return
        val app = context.applicationContext
        if (context is Activity && !consentAsked) {
            withConsent(context) { start(context, config) }
            return
        }
        if (config.useAdmob && !admobStarted && adsAllowed(app)) {
            admobStarted = true
            runCatching { MobileAds.initialize(app) {} }
        }
        if (config.useUnity && !unityStarted && config.unityGameId.isNotBlank()) {
            unityStarted = true
            runCatching {
                UnityAds.initialize(app, config.unityGameId, config.testMode, object : IUnityAdsInitializationListener {
                    override fun onInitializationComplete() {}
                    override fun onInitializationFailed(error: UnityAds.UnityAdsInitializationError?, message: String?) {
                        unityStarted = false
                    }
                })
            }
        }
    }

    /**
     * The Owner's own account always gets Google's test ads, even when real ads are live for everybody
     * else: clicking or tapping your own real ads can get the AdMob account banned.
     */
    private fun admobUnit(config: AdsConfig, own: String, test: String): String {
        val isOwner = runCatching {
            com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid == com.example.data.local.AppConstants.OWNER_UID
        }.getOrDefault(false)
        return if (config.testMode || own.isBlank() || isOwner) test else own
    }

    /** Shows a full screen ad. [done] is called when it is closed, or when there was none. */
    fun interstitial(activity: Activity, config: AdsConfig, done: () -> Unit) {
        if (!config.enabled) return done()
        var finished = false
        val finish = { if (!finished) { finished = true; done() } }
        fun unity() {
            if (!config.useUnity || config.unityInterstitial.isBlank()) return finish()
            showUnity(activity, config.unityInterstitial, { finish() }, finish)
        }
        if (!config.useAdmob || !adsAllowed(activity)) return unity()
        runCatching {
            InterstitialAd.load(
                activity, admobUnit(config, config.admobInterstitial, TEST_INTERSTITIAL),
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(ad: InterstitialAd) {
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() = finish()
                            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                                lastError = "AdMob show: ${error.message}"
                                unity()
                            }
                        }
                        ad.show(activity)
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        lastError = "AdMob code ${error.code}: ${error.message.substringBefore(" <")} [${if (config.testMode) "test mode" else "unit " + config.admobInterstitial.takeLast(10)}]"
                        unity()
                    }
                }
            )
        }.onFailure { unity() }
    }

    /** Shows a video ad. [result] is true only when the video was watched to the end. */
    fun rewarded(activity: Activity, config: AdsConfig, checkin: Boolean = false, result: (Boolean) -> Unit) {
        val admobId = if (checkin && config.admobCheckin.isNotBlank()) config.admobCheckin else config.admobRewarded
        val unityId = if (checkin && config.unityCheckin.isNotBlank()) config.unityCheckin else config.unityRewarded
        if (!config.enabled) return result(false)
        var finished = false
        val finish = { ok: Boolean -> if (!finished) { finished = true; result(ok) } }
        fun unity() {
            if (!config.useUnity || unityId.isBlank()) return finish(false)
            showUnity(activity, unityId, { finish(true) }, { finish(false) })
        }
        if (!config.useAdmob || !adsAllowed(activity)) return unity()
        runCatching {
            RewardedAd.load(
                activity, admobUnit(config, admobId, TEST_REWARDED),
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        var earned = false
                        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() = finish(earned)
                            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                                lastError = "AdMob show: ${error.message}"
                                unity()
                            }
                        }
                        ad.show(activity) { earned = true }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        lastError = "AdMob code ${error.code}: ${error.message.substringBefore(" <")} [${if (config.testMode) "test mode" else "unit " + admobId.takeLast(10)}]"
                        unity()
                    }
                }
            )
        }.onFailure { unity() }
    }

    private fun showUnity(activity: Activity, placement: String, completed: () -> Unit, failed: () -> Unit) {
        runCatching {
            UnityAds.load(placement, object : IUnityAdsLoadListener {
                override fun onUnityAdsAdLoaded(placementId: String?) {
                    UnityAds.show(activity, placement, UnityAdsShowOptions(), object : IUnityAdsShowListener {
                        override fun onUnityAdsShowFailure(p: String?, error: UnityAds.UnityAdsShowError?, message: String?) = failed()
                        override fun onUnityAdsShowStart(p: String?) {}
                        override fun onUnityAdsShowClick(p: String?) {}
                        override fun onUnityAdsShowComplete(p: String?, state: UnityAds.UnityAdsShowCompletionState?) {
                            if (state == UnityAds.UnityAdsShowCompletionState.COMPLETED) completed() else failed()
                        }
                    })
                }

                override fun onUnityAdsFailedToLoad(p: String?, error: UnityAds.UnityAdsLoadError?, message: String?) = failed()
            })
        }.onFailure { failed() }
    }

    /** The banner. It is used on the Ads screen only. */
    @Composable
    fun Banner(config: AdsConfig, modifier: Modifier = Modifier) {
        val bannerContext = androidx.compose.ui.platform.LocalContext.current
        if (!config.enabled || !config.useAdmob || !adsAllowed(bannerContext)) return
        AndroidView(
            modifier = modifier.fillMaxWidth(),
            factory = { context ->
                AdView(context).apply {
                    setAdSize(AdSize.BANNER)
                    adUnitId = admobUnit(config, config.admobBanner, TEST_BANNER)
                    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    runCatching { loadAd(AdRequest.Builder().build()) }
                }
            }
        )
    }
}
