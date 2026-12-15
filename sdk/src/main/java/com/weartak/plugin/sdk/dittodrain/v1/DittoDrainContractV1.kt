package com.weartak.plugin.sdk.dittodrain.v1

/**
 * Draft plugin-owned runtime drain control, independent of lifecycle and chat versions.
 * The explicit service identifiers below are a draft, not an advertised capability.
 * The dedicated binding permission is not implemented here; its signer eligibility must
 * be verified before advertising the service. This SDK implements no discovery,
 * persistence, authentication, or teardown.
 *
 * Bind and verify the actual plugin package and current signer before using an endpoint.
 * The plugin authenticates actual calling UID, host package and current signer, then under
 * the admission lock rechecks the exact connection, session Binder and positive generation.
 * Binder possession and operation ID are not authorization. The endpoint must be bound to
 * one authenticated connection and invalidated on replacement or death. The session and
 * generation identify the actual live exclusive ownership lease, including the
 * IDittoOwnershipV1 lease where used; a transport session or lifecycle counter is not a
 * substitute. Without such a lease this control is unavailable. The host verifies the
 * resolved service's exact component, UID, export and BIND_PERMISSION, including its
 * verified signature-level protection and declaring package; it binds off the main thread
 * and observes endpoint death. The service must verify the actual caller independently
 * of manifest permission checks. Its permission must restrict binding to verified host
 * signers without widening an unrelated service's permission. On platforms where that
 * restriction or an authorized host's eligibility cannot be established, fail closed.
 * Android knownSigner/knownCerts support starts at API 31; do not weaken protection for
 * different-signer hosts on API 30. Verify installed host permission grants, signer rotation,
 * and both installation orders. Drain permission alone does not grant ownership access.
 * Losing or unbinding the drain connection invalidates drain authority but does not release
 * the ownership lease or clear uncertainty.
 *
 * Before calling beginDrain, the host durably fences replacement/restart and persists the
 * authenticated plugin/runtime instance, lease identity and a freshly random 128-bit operation
 * ID. If this persistence fails, do not invoke. IDs are 32 lowercase hexadecimal characters;
 * shape validation cannot verify entropy. The plugin binds each accepted ID to exactly one
 * lease and rejects reuse for another. Repeating beginDrain for the same live lease and ID
 * observes the same operation and must not start another. A status lookup never starts one.
 *
 * Begin atomically closes admission across every plugin entrypoint and process for that
 * runtime and fences admitted dispatch before returning PENDING; teardown runs asynchronously.
 * A repeat may return the recorded terminal outcome, and status does not wait for teardown.
 * DRAINED asserts all previously admitted plugin runtime work and deferred side effects have
 * completed, workers and transports terminated, and the native instance is absent or closed
 * successfully. It does not assert completion of host callbacks or effects.
 *
 * The host independently fences admission, delivery and dispatch and drains its own admitted
 * work and effects. Both host and plugin barriers must complete before replacement. The plugin
 * drains local transport work without waiting for a host transport-close acknowledgment, but
 * must still account for every admitted plugin-side deferred effect; if it cannot prove this,
 * the outcome is UNCERTAIN. Already-sent Binder callbacks/replies cannot be recalled: hosts
 * must fence and reject stale deliveries too.
 * DRAINED is monotonic for this exact operation and retains the admission/restart fence until
 * an explicitly authorized new ownership generation. It is a trusted plugin assertion, not
 * independent proof; actual implementations must demonstrate those conditions.
 *
 * PENDING, UNCERTAIN, unknown or malformed responses, timeout, lost replies, Binder death,
 * unavailable/unsupported endpoints, plugin crash, or loss of operation records never prove
 * drain. The host retains its durable uncertainty fence across process restart and must not
 * transfer ownership or start another engine without independently established safety.
 * Same-operation status can resolve uncertainty only while the original authenticated
 * connection and lease are live and the plugin still has the matching operation record.
 * A new Binder or generation cannot recover or clear an older lease's fence. No durable
 * cross-restart recovery protocol is defined here; otherwise remain fail-closed until full
 * shutdown is independently proven. Data clear or record loss is not proof of shutdown.
 *
 * Rejections must occur before this invocation has any effect; they do not prove that an
 * earlier ambiguous invocation had no effect or clear an existing fence. Never wait for
 * drain while holding ownership locks or count the drain/status calls themselves as work.
 */
object DittoDrainContractV1 {
    const val VERSION = 1
    const val VERSION_UNAVAILABLE = 0

    const val PLUGIN_PACKAGE = "com.weartak.plugin.ditto"
    const val SERVICE = "com.weartak.plugin.ditto.runtime.DittoDrainServiceV1"
    const val ACTION = "com.weartak.plugin.ditto.action.DRAIN_V1"
    const val BIND_PERMISSION = "com.weartak.plugin.ditto.permission.BIND_DITTO_DRAIN_V1"

    const val PENDING = 0
    const val DRAINED = 1
    const val UNCERTAIN = 2
    const val INVALID_ARGUMENT = 3
    const val UNAUTHORIZED = 4
    const val INACTIVE_LEASE = 5
    const val OPERATION_CONFLICT = 6
    const val NOT_FOUND = 7
    const val UNAVAILABLE = 8

    fun isValidOperationId(value: String?): Boolean =
        value != null && value.length == 32 && value.all { it in '0'..'9' || it in 'a'..'f' }

    fun isKnownResult(value: Int): Boolean = value in PENDING..UNAVAILABLE
}
