package com.autodialer.helper

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Stores the user's preferred outgoing-call SIM and maps it to the PhoneAccount
 * exposed by Android Telecom. No SIM is selected silently when an explicit SIM
 * cannot be resolved.
 */
object SimSelectionManager {
    const val MODE_SYSTEM_DEFAULT = "system_default"
    const val MODE_ASK_EVERY_TIME = "ask_every_time"
    const val MODE_SIM_1 = "sim_1"
    const val MODE_SIM_2 = "sim_2"

    private const val PREFS = "sim_selection"
    private const val KEY_MODE = "mode"
    private const val KEY_SUBSCRIPTION_ID = "subscription_id"

    data class SimOption(
        val subscriptionId: Int,
        val slotIndex: Int,
        val displayName: String,
        val carrierName: String
    ) {
        val label: String
            get() = "SIM ${slotIndex + 1} · ${displayName.ifBlank { carrierName.ifBlank { "Mobile network" } }}"
    }

    fun activeSims(context: Context): List<SimOption> {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            return emptyList()
        }
        return try {
            val manager = context.getSystemService(SubscriptionManager::class.java)
            manager?.activeSubscriptionInfoList.orEmpty()
                .sortedBy { it.simSlotIndex }
                .map { it.toOption() }
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: RuntimeException) {
            emptyList()
        }
    }

    private fun SubscriptionInfo.toOption() = SimOption(
        subscriptionId = subscriptionId,
        slotIndex = simSlotIndex,
        displayName = displayName?.toString().orEmpty(),
        carrierName = carrierName?.toString().orEmpty()
    )

    fun mode(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_MODE, MODE_SYSTEM_DEFAULT) ?: MODE_SYSTEM_DEFAULT

    fun selectedSubscriptionId(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_SUBSCRIPTION_ID, SubscriptionManager.INVALID_SUBSCRIPTION_ID)

    fun saveSelection(context: Context, mode: String, subscriptionId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_MODE, mode)
            .putInt(KEY_SUBSCRIPTION_ID, subscriptionId)
            .apply()
    }

    fun summary(context: Context): String {
        return when (mode(context)) {
            MODE_ASK_EVERY_TIME -> "Ask every time · Android SIM prompt"
            MODE_SIM_1, MODE_SIM_2 -> {
                val selected = activeSims(context).firstOrNull { it.subscriptionId == selectedSubscriptionId(context) }
                selected?.label ?: "Selected SIM unavailable · choose again"
            }
            else -> "System default · managed by Android"
        }
    }

    /**
     * Adds the explicit Telecom account to ACTION_CALL. For System Default and
     * Ask Every Time we intentionally leave the account unset and let Android
     * apply the device's configured outgoing-call preference.
     *
     * Returns a user-readable error when an explicitly selected SIM cannot be
     * mapped to an active Telecom PhoneAccount.
     */
    fun applyToCallIntent(context: Context, intent: Intent): String? {
        val selectedMode = mode(context)
        if (selectedMode == MODE_SYSTEM_DEFAULT || selectedMode == MODE_ASK_EVERY_TIME) return null

        val subscriptionId = selectedSubscriptionId(context)
        val active = activeSims(context).firstOrNull { it.subscriptionId == subscriptionId }
            ?: return "Your selected SIM is no longer active. Open Settings → SIM selection and choose an active SIM."

        return try {
            val telecom = context.getSystemService(TelecomManager::class.java)
                ?: return "Android Telecom is unavailable. The call was not started."
            val telephony = context.getSystemService(TelephonyManager::class.java)
            val accountHandle: PhoneAccountHandle? = telecom.callCapablePhoneAccounts.firstNotNullOfOrNull { handle ->
                val account = telecom.getPhoneAccount(handle)
                if (account == null || !account.hasCapabilities(PhoneAccount.CAPABILITY_SIM_SUBSCRIPTION)) {
                    null
                } else {
                    // Public subscription-to-account lookup is available from API 30.
                    // On Android 10, only use a numeric account ID if the OEM exposes one;
                    // otherwise fail safely rather than guessing from an ICCID or account order.
                    val accountSubscriptionId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        telephony?.getSubscriptionId(handle) ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    } else {
                        handle.id.toIntOrNull() ?: SubscriptionManager.INVALID_SUBSCRIPTION_ID
                    }
                    if (accountSubscriptionId == active.subscriptionId) handle else null
                }
            }
            if (accountHandle == null) {
                "Android has not exposed a calling account for ${active.label}. Check that this SIM is enabled for calls. The call was not started."
            } else {
                intent.putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, accountHandle)
                null
            }
        } catch (_: SecurityException) {
            "RingFlow cannot access the SIM calling account. Check Phone permissions and try again."
        } catch (_: RuntimeException) {
            "Android could not resolve the selected SIM calling account. The call was not started."
        }
    }
}
