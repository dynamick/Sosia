package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.example.R
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private const val ADS_TAG = "SosiaAdsManager"
private const val GOOGLE_TEST_APP_ID_PREFIX = "ca-app-pub-3940256099942544"

enum class RewardedAdState {
    Idle,
    Loading,
    Ready,
    Showing,
    Unavailable,
}

/**
 * Centralized Google AdMob + UMP (EU/GDPR) Consent manager for Sosia.
 * - Handles UMP consent gathering and privacy options requirement detection.
 * - Initializes MobileAds safely on a background thread once consent permits ad requests.
 * - Preloads and presents Rewarded Ads with automatic reload and graceful fallback on no-fill.
 */
object SosiaAdsManager {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mobileAdsInitStarted = AtomicBoolean(false)
    private val consentFlowStarted = AtomicBoolean(false)

    private var cachedRewardedAd: RewardedAd? = null

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val _rewardedAdState = MutableStateFlow(RewardedAdState.Idle)
    val rewardedAdState: StateFlow<RewardedAdState> = _rewardedAdState.asStateFlow()

    fun isUsingTestAdUnits(context: Context): Boolean {
        val appId = runCatching { context.getString(R.string.admob_app_id) }.getOrDefault("")
        return appId.startsWith(GOOGLE_TEST_APP_ID_PREFIX)
    }

    /**
     * Runs Google UMP consent check and initializes the Google Mobile Ads SDK once allowed.
     * Safe to invoke from MainActivity.onCreate().
     */
    fun initializeConsentAndAds(activity: Activity) {
        val appContext = activity.applicationContext
        val isTestMode = isUsingTestAdUnits(appContext)

        try {
            val consentInformation = UserMessagingPlatform.getConsentInformation(appContext)
            updatePrivacyOptionsStatus(consentInformation)

            // If consent was already obtained in a prior session, initialize SDK immediately
            if (consentInformation.canRequestAds()) {
                _canRequestAds.value = true
                initializeMobileAdsOnce(appContext)
            }

            if (!consentFlowStarted.compareAndSet(false, true)) {
                return
            }

            val params = ConsentRequestParameters.Builder()
                .setTagForUnderAgeOfConsent(false)
                .build()

            consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (activity.isFinishing || activity.isDestroyed) return@requestConsentInfoUpdate
                    UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                        if (formError != null) {
                            Log.w(
                                ADS_TAG,
                                "UMP consent form notice: [${formError.errorCode}] ${formError.message}",
                            )
                        }
                        updatePrivacyOptionsStatus(consentInformation)
                        if (consentInformation.canRequestAds() || isTestMode) {
                            _canRequestAds.value = true
                            initializeMobileAdsOnce(appContext)
                        }
                    }
                },
                { requestError ->
                    Log.w(
                        ADS_TAG,
                        "UMP consent update failed: [${requestError.errorCode}] ${requestError.message}",
                    )
                    updatePrivacyOptionsStatus(consentInformation)
                    // In production, strictly obey UMP canRequestAds(); in Google test-ID mode,
                    // allow test ads when no Funding Choices form is configured for the sample App ID.
                    if (consentInformation.canRequestAds() || isTestMode) {
                        _canRequestAds.value = true
                        initializeMobileAdsOnce(appContext)
                    }
                },
            )
        } catch (t: Throwable) {
            Log.w(ADS_TAG, "Unexpected UMP initialization error", t)
            if (isTestMode) {
                _canRequestAds.value = true
                initializeMobileAdsOnce(appContext)
            }
        }
    }

    private fun updatePrivacyOptionsStatus(consentInformation: ConsentInformation) {
        _privacyOptionsRequired.value =
            consentInformation.privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
    }

    private fun initializeMobileAdsOnce(appContext: Context) {
        if (!mobileAdsInitStarted.compareAndSet(false, true)) return
        backgroundScope.launch {
            try {
                MobileAds.initialize(appContext) {
                    _isSdkInitialized.value = true
                    Log.d(ADS_TAG, "Google Mobile Ads SDK initialized.")
                }
            } catch (t: Throwable) {
                Log.w(ADS_TAG, "MobileAds.initialize failed", t)
                mobileAdsInitStarted.set(false)
            }
        }
    }

    /**
     * Opens the Google UMP privacy options form so EEA/UK users can update ad consent choices.
     */
    fun showPrivacyOptionsForm(
        activity: Activity,
        onDismissed: (errorMessage: String?) -> Unit,
    ) {
        mainHandler.post {
            if (activity.isFinishing || activity.isDestroyed) {
                onDismissed(null)
                return@post
            }
            try {
                UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                    val consentInformation = UserMessagingPlatform.getConsentInformation(activity.applicationContext)
                    updatePrivacyOptionsStatus(consentInformation)
                    val allowed = consentInformation.canRequestAds()
                    _canRequestAds.value = allowed
                    if (!allowed) {
                        cachedRewardedAd = null
                        _rewardedAdState.value = RewardedAdState.Idle
                    }
                    onDismissed(formError?.message)
                }
            } catch (t: Throwable) {
                Log.w(ADS_TAG, "Failed to open privacy options form", t)
                onDismissed(t.localizedMessage)
            }
        }
    }

    /**
     * Preloads a Rewarded Ad in the background so it is ready with zero wait when requested.
     */
    fun preloadRewardedAd(context: Context) {
        val appContext = context.applicationContext
        if (!_canRequestAds.value || !_isSdkInitialized.value) return
        if (cachedRewardedAd != null || _rewardedAdState.value == RewardedAdState.Loading ||
            _rewardedAdState.value == RewardedAdState.Showing
        ) {
            return
        }

        mainHandler.post {
            loadRewardedInternal(appContext, onLoaded = null, onFailed = null)
        }
    }

    /**
     * Displays a Rewarded Ad. If already preloaded, shows immediately; otherwise loads on-demand
     * and shows as soon as it arrives. Calls [onRewardEarned] only when the user completes the ad.
     */
    fun showRewardedAd(
        activity: Activity,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit,
    ) {
        val appContext = activity.applicationContext
        if (!_canRequestAds.value) {
            onUnavailable()
            return
        }
        if (!_isSdkInitialized.value) {
            initializeMobileAdsOnce(appContext)
        }

        mainHandler.post {
            if (activity.isFinishing || activity.isDestroyed) {
                onUnavailable()
                return@post
            }
            val readyAd = cachedRewardedAd
            if (readyAd != null) {
                cachedRewardedAd = null
                presentRewardedAd(activity, readyAd, onRewardEarned, onUnavailable)
            } else {
                loadRewardedInternal(
                    appContext = appContext,
                    onLoaded = { loadedAd ->
                        if (activity.isFinishing || activity.isDestroyed) {
                            cachedRewardedAd = loadedAd
                            _rewardedAdState.value = RewardedAdState.Ready
                        } else {
                            cachedRewardedAd = null
                            presentRewardedAd(activity, loadedAd, onRewardEarned, onUnavailable)
                        }
                    },
                    onFailed = {
                        onUnavailable()
                    },
                )
            }
        }
    }

    private fun loadRewardedInternal(
        appContext: Context,
        onLoaded: ((RewardedAd) -> Unit)?,
        onFailed: (() -> Unit)?,
    ) {
        val unitId = runCatching { appContext.getString(R.string.admob_rewarded_unit_id) }
            .getOrDefault("")
            .trim()
        if (unitId.isBlank()) {
            _rewardedAdState.value = RewardedAdState.Unavailable
            onFailed?.invoke()
            return
        }

        _rewardedAdState.value = RewardedAdState.Loading
        try {
            RewardedAd.load(
                appContext,
                unitId,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(ad: RewardedAd) {
                        Log.d(ADS_TAG, "Rewarded ad loaded.")
                        if (onLoaded != null) {
                            onLoaded(ad)
                        } else {
                            cachedRewardedAd = ad
                            _rewardedAdState.value = RewardedAdState.Ready
                        }
                    }

                    override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                        Log.w(ADS_TAG, "Rewarded ad failed to load: ${loadAdError.message}")
                        cachedRewardedAd = null
                        _rewardedAdState.value = RewardedAdState.Unavailable
                        onFailed?.invoke()
                    }
                },
            )
        } catch (t: Throwable) {
            Log.w(ADS_TAG, "RewardedAd.load threw exception", t)
            cachedRewardedAd = null
            _rewardedAdState.value = RewardedAdState.Unavailable
            onFailed?.invoke()
        }
    }

    private fun presentRewardedAd(
        activity: Activity,
        ad: RewardedAd,
        onRewardEarned: () -> Unit,
        onUnavailable: () -> Unit,
    ) {
        val appContext = activity.applicationContext
        _rewardedAdState.value = RewardedAdState.Showing
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                _rewardedAdState.value = RewardedAdState.Idle
                preloadRewardedAd(appContext)
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                Log.w(ADS_TAG, "Rewarded ad failed to show: ${adError.message}")
                _rewardedAdState.value = RewardedAdState.Unavailable
                onUnavailable()
                preloadRewardedAd(appContext)
            }
        }
        try {
            ad.show(activity) { rewardItem ->
                Log.d(ADS_TAG, "User earned reward: ${rewardItem.amount} ${rewardItem.type}")
                onRewardEarned()
            }
        } catch (t: Throwable) {
            Log.w(ADS_TAG, "RewardedAd.show threw exception", t)
            _rewardedAdState.value = RewardedAdState.Unavailable
            onUnavailable()
        }
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
