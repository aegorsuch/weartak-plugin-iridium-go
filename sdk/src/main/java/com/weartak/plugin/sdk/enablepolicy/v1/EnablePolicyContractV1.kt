package com.weartak.plugin.sdk.enablepolicy.v1

import android.os.BadParcelableException
import android.os.Bundle
import android.os.ParcelFormatException

/**
 * Optional host-authoritative enabled-policy wire. The SDK implements no policy,
 * authentication, persistence, runtime transitions or recovery.
 *
 * Register once on the same live authenticated preactivation or active binding;
 * link the callback to death, reject replacement, then read the current state.
 * Register, read, and state updates must be serialized so a change cannot fall
 * between registration and the read. Every call and callback validates actual
 * Binder UID, package, current signer, session and binding. Callbacks are
 * reorderable, lossy hints, never authorization or proof of application.
 *
 * The host durably serializes monotonic, non-reused revisions across enabled,
 * network-lock and phone-management transitions. It closes admission while
 * any transition is not durably serialized, and fails closed on restart until
 * authoritative volatile phone state is reconstructed. The host checks current
 * lock conditions and expected revision atomically for local enable requests;
 * trusted Android managed updates follow their existing distinct authority and
 * must not drop unrelated settings. Existing phone-managed navigation and
 * privileged command restrictions remain path-specific. This interface carries
 * neither identities nor privileged commands.
 *
 * ACCEPTED_PENDING means only host admission, never plugin application. A lost
 * request reply is uncertain; first revoke and drain the old binding's admitted
 * requests before reconciliation. Rereading state does not establish which
 * request succeeded. There is no idempotent retry promise. On policy changes or death,
 * fence traffic, drain affected app work, and durably apply the latest revision
 * before reporting APPLIED. Host reports for stale revisions cannot clear
 * pending; FAILED for a revision remains until successful application is
 * attested or a newer revision supersedes it and becomes pending.
 * The host closes admission before publishing a transition and cannot infer
 * native success from callback delivery or host storage.
 * Registration and latest revision must be reconciled before promotion or
 * admission; callbacks may be missed, so resync after rebind. These contracts
 * alone do not prove cross-process atomicity or termination.
 */
object EnablePolicyContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.enablepolicy.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.enablepolicy.v1"

    const val KEY_CODE = "code"
    const val KEY_REVISION = "revision"
    const val KEY_DESIRED_ENABLED = "desiredEnabled"
    const val KEY_LOCAL_ENABLE_BLOCKED = "localEnableBlocked"
    const val KEY_MENU_NAVIGATION_BLOCKED = "menuNavigationBlocked"
    const val KEY_APPLICATION = "application"

    const val PENDING = 1
    const val APPLIED = 2
    const val FAILED = 3

    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val BUSY = 4
    const val STALE = 5
    const val UNAVAILABLE = 6
    const val UNCERTAIN = 7

    const val REQUEST_ACCEPTED_PENDING = 0
    const val REQUEST_STALE = 1
    const val REQUEST_LOCKED = 2
    const val REQUEST_INVALID = 3
    const val REQUEST_UNAUTHORIZED = 4
    const val REQUEST_INACTIVE = 5
    const val REQUEST_BUSY = 6
    const val REQUEST_UNAVAILABLE = 7
    const val REQUEST_UNCERTAIN = 8

    /** Checks metadata shape only, never authorization or actual application. */
    fun isValidReadResult(result: Bundle?): Boolean = try {
        validReadResult(result)
    } catch (_: BadParcelableException) {
        false
    } catch (_: ParcelFormatException) {
        false
    }

    @Suppress("DEPRECATION")
    private fun validReadResult(result: Bundle?): Boolean {
        if (result == null) return false
        val code = result.get(KEY_CODE) as? Int ?: return false
        if (code !in OK..UNCERTAIN) return false
        if (code != OK) return result.keySet() == setOf(KEY_CODE)
        if (result.keySet() != setOf(
                KEY_CODE, KEY_REVISION, KEY_DESIRED_ENABLED, KEY_LOCAL_ENABLE_BLOCKED,
                KEY_MENU_NAVIGATION_BLOCKED, KEY_APPLICATION,
            )
        ) return false
        val revision = result.get(KEY_REVISION) as? Long ?: return false
        val application = result.get(KEY_APPLICATION) as? Int ?: return false
        return revision > 0 && application in PENDING..FAILED &&
            result.get(KEY_DESIRED_ENABLED) is Boolean &&
            result.get(KEY_LOCAL_ENABLE_BLOCKED) is Boolean &&
            result.get(KEY_MENU_NAVIGATION_BLOCKED) is Boolean
    }
}
