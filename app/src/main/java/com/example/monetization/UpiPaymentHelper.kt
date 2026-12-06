package com.example.monetization

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import java.util.Locale

sealed interface UpiPaymentResult {
    data class Success(val txnRef: String?, val approvalRef: String?) : UpiPaymentResult
    data class Pending(val message: String) : UpiPaymentResult
    data class Failed(val message: String) : UpiPaymentResult
    data object Cancelled : UpiPaymentResult
}

object UpiPaymentHelper {
    const val MONTHLY_AMOUNT_INR = "50.00"
    val upiId: String get() = BuildConfig.UPI_PAYMENT_ID

    fun buildPaymentIntent(txnRef: String = "SPV${System.currentTimeMillis()}"): Intent {
        val uri = Uri.Builder()
            .scheme("upi")
            .authority("pay")
            .appendQueryParameter("pa", upiId)
            .appendQueryParameter("pn", "Sugar Pop Vault")
            .appendQueryParameter("tn", "Monthly Ad-Free & Unlimited Boosters")
            .appendQueryParameter("am", MONTHLY_AMOUNT_INR)
            .appendQueryParameter("cu", "INR")
            .appendQueryParameter("tr", txnRef)
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    fun hasUpiHandler(context: Context): Boolean {
        val intent = buildPaymentIntent()
        return intent.resolveActivity(context.packageManager) != null
    }

    fun copyUpiIdToClipboard(context: Context) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("UPI ID", upiId))
    }

    fun parseActivityResult(resultCode: Int, data: Intent?): UpiPaymentResult {
        val rawResponse = data?.getStringExtra("response")
            ?: data?.getStringExtra("Status")
            ?: data?.getStringExtra("status")
        return parseRawResponse(rawResponse, isCanceled = resultCode == android.app.Activity.RESULT_CANCELED)
    }

    internal fun parseRawResponse(rawResponse: String?, isCanceled: Boolean = false): UpiPaymentResult {
        if (rawResponse.isNullOrBlank()) {
            return if (isCanceled) {
                UpiPaymentResult.Cancelled
            } else {
                UpiPaymentResult.Failed("UPI payment did not return a confirmation status.")
            }
        }

        val parsed = parseResponseMap(rawResponse)
        val status = (parsed["status"] ?: rawResponse).trim().uppercase(Locale.US)
        val txnRef = parsed["txnref"] ?: parsed["txnid"]
        val approvalRef = parsed["approvalrefno"]

        return when {
            status.contains("SUCCESS") -> UpiPaymentResult.Success(txnRef, approvalRef)
            status.contains("SUBMITTED") || status.contains("PENDING") -> {
                UpiPaymentResult.Pending("UPI payment is pending confirmation from your bank.")
            }
            status.contains("CANCEL") -> UpiPaymentResult.Cancelled
            else -> UpiPaymentResult.Failed("UPI payment status: $status")
        }
    }

    internal fun parseResponseMap(response: String): Map<String, String> {
        val map = mutableMapOf<String, String>()
        response.split("&").forEach { pair ->
            val parts = pair.split("=", limit = 2)
            if (parts.size == 2) {
                map[parts[0].trim().lowercase(Locale.US)] = parts[1].trim()
            }
        }
        return map
    }
}
