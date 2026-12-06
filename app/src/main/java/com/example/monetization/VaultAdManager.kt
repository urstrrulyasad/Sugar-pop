package com.example.monetization

import android.app.Activity
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

object VaultAdManager {
    private const val TAG = "VaultAdManager"
    private const val INTERSTITIAL_COOLDOWN_MS = 45_000L

    private val initialized = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var interstitialAd: InterstitialAd? = null
    @Volatile
    private var isLoadingInterstitial = false
    @Volatile
    private var lastInterstitialShownMs = 0L
    private var mediaViewCount = 0

    private fun isRobolectricTest(): Boolean {
        return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }

    fun initialize(context: Context) {
        if (!BuildConfig.MONETIZATION_ENABLED || isRobolectricTest()) return
        if (!initialized.compareAndSet(false, true)) return

        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                MobileAds.initialize(appContext) {
                    preloadInterstitial(appContext)
                }
            }.onFailure {
                Log.w(TAG, "MobileAds init skipped: ${it.message}")
            }
        }
    }

    fun preloadInterstitial(context: Context) {
        if (!BuildConfig.MONETIZATION_ENABLED || isRobolectricTest()) return
        if (interstitialAd != null || isLoadingInterstitial) return

        val appContext = context.applicationContext
        isLoadingInterstitial = true
        CoroutineScope(Dispatchers.Main).launch {
            runCatching {
                InterstitialAd.load(
                    appContext,
                    BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            interstitialAd = ad
                            isLoadingInterstitial = false
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            interstitialAd = null
                            isLoadingInterstitial = false
                            Log.d(TAG, "Interstitial failed to load: ${error.message}")
                        }
                    }
                )
            }.onFailure {
                isLoadingInterstitial = false
            }
        }
    }

    fun maybeShowInterstitial(
        activity: Activity?,
        isAdFree: Boolean,
        forceCheck: Boolean = false,
        onBeforeAd: () -> Unit = {},
        onComplete: () -> Unit = {}
    ) {
        if (!BuildConfig.MONETIZATION_ENABLED || isAdFree || activity == null || activity.isFinishing || isRobolectricTest()) {
            onComplete()
            return
        }

        mediaViewCount++
        val now = System.currentTimeMillis()
        val cooldownReady = (now - lastInterstitialShownMs) >= INTERSTITIAL_COOLDOWN_MS
        val matchesCadence = forceCheck || mediaViewCount == 1 || mediaViewCount % 2 == 0

        val ad = interstitialAd
        if (!cooldownReady || !matchesCadence || ad == null) {
            if (ad == null) {
                preloadInterstitial(activity)
            }
            onComplete()
            return
        }

        interstitialAd = null
        lastInterstitialShownMs = now
        onBeforeAd()

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(activity)
                onComplete()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadInterstitial(activity)
                onComplete()
            }
        }
        runCatching {
            ad.show(activity)
        }.onFailure {
            preloadInterstitial(activity)
            onComplete()
        }
    }
}

@Composable
fun VaultBannerAd(
    isAdFree: Boolean,
    priceLabel: String,
    onUpgradeClick: () -> Unit,
    modifier: Modifier = Modifier,
    darkOverlay: Boolean = false
) {
    if (!BuildConfig.MONETIZATION_ENABLED || isAdFree) return

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var adLoaded by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(
                if (darkOverlay) Color.Black.copy(alpha = 0.86f)
                else MaterialTheme.colorScheme.surfaceContainerLow
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("vault_banner_ad_container"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Subtle upgrade strip so users can opt into the ₹50/mo Ad-Free subscription right from the ad slot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Ad-supported Vault",
                style = MaterialTheme.typography.labelSmall,
                color = if (darkOverlay) Color.White.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                modifier = Modifier
                    .clickable(onClick = onUpgradeClick)
                    .testTag("banner_remove_ads_btn")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Remove Ads · $priceLabel",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        if (!Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (adLoaded) 50.dp else 0.dp),
                contentAlignment = Alignment.Center
            ) {
                val widthDp = maxWidth.value.toInt().coerceIn(300, 728)
                val adView = remember(context, widthDp) {
                    runCatching {
                        AdView(context).apply {
                            adUnitId = BuildConfig.ADMOB_BANNER_UNIT_ID
                            setAdSize(
                                AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(
                                    context,
                                    widthDp
                                )
                            )
                            adListener = object : AdListener() {
                                override fun onAdLoaded() {
                                    adLoaded = true
                                }
                            }
                            loadAd(AdRequest.Builder().build())
                        }
                    }.getOrNull()
                }

                if (adView != null) {
                    DisposableEffect(lifecycleOwner, adView) {
                        val observer = LifecycleEventObserver { _, event ->
                            when (event) {
                                Lifecycle.Event.ON_RESUME -> runCatching { adView.resume() }
                                Lifecycle.Event.ON_PAUSE -> runCatching { adView.pause() }
                                else -> Unit
                            }
                        }
                        lifecycleOwner.lifecycle.addObserver(observer)
                        onDispose {
                            lifecycleOwner.lifecycle.removeObserver(observer)
                            runCatching { adView.destroy() }
                        }
                    }

                    AndroidView(
                        factory = { adView },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
