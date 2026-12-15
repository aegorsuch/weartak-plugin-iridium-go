package com.weartak.plugin.sdk.activation.v1

/**
 * Negotiated readiness wire only; the SDK does not implement startup or fencing.
 *
 * A host may expose this control only on an authenticated preactivation binding.
 * Registration advertises unavailable and normal traffic stays closed until
 * migration, native startup and host-side revalidation complete. Promotion uses
 * the same session and must not replace it or reset admission accounting.
 *
 * READY means promotion committed and is idempotent for the same live session.
 * Other results except UNCERTAIN must not commit promotion. Native readiness is
 * an authenticated plugin assertion, not independently verified by the SDK.
 * A lost reply is uncertain: close admission and revoke/drain; neither status nor
 * a new registration alone proves in-flight work has stopped.
 */
object TransportReadinessContractV1 {
    const val VERSION = 1
    const val EXTRA_VERSION = "com.weartak.plugin.activation.version"
    const val EXTRA_CONTROL = "com.weartak.plugin.activation.v1"

    const val READY = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val MIGRATION_REQUIRED = 4
    const val UNAVAILABLE = 5
    const val UNCERTAIN = 6
}
