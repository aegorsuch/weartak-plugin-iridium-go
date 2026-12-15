package com.weartak.plugin.sdk.brokerretirement.v1

/**
 * Optional migration-only broker retirement wire. The SDK implements no
 * authentication, admission control, cancellation or drain.
 *
 * Authenticate the actual caller UID, package, current signer, session and
 * live binding. Binder possession or a session ID is not authorization.
 * Serialize retirement against registration and promotion. Close admission
 * and revoke the registration before waiting, reject stale calls, and wait
 * boundedly without holding transport locks. Exclude the retirement call itself
 * from the drain.
 *
 * RETIRED attests that all previously admitted host migration and policy
 * operations and their deferred host-side effects have finished, including
 * cancellation and completion of policy observer work. It does not cover
 * already-sent callbacks or Binder replies, plugin-side work or native shutdown.
 * The plugin must independently close admission and drain its own calls,
 * callbacks and replies before reuse.
 *
 * Missing capability, any non-RETIRED result, death, timeout or lost reply
 * never proves drain. Timeout or an ambiguous outcome is UNCERTAIN. Repeating
 * the call is not promised to recover a lost result or prove retirement.
 */
object BrokerRetirementContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.brokerretirement.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.brokerretirement.v1"

    const val RETIRED = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val BUSY = 4
    const val UNAVAILABLE = 5
    const val UNCERTAIN = 6
}
