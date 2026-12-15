package com.weartak.plugin.sdk.dittolifetime.v1

/**
 * Optional, independently versioned lifetime wire. No SDK code establishes authentication,
 * process isolation, durable storage, native teardown or a recovery witness. Neither a version
 * nor GRANTED qualifies an implementation or proves native quiescence. The authenticated,
 * side-effect-free version probe requires no lease and exposes no runtime state.
 *
 * Bootstrap uses an explicitly bound plugin-owned broker. The host verifies the exact installed
 * component, UID, package, current signer and signature-level permission; the broker also
 * authenticates the actual host caller. Bind off the main thread. Unsupported or unverifiable
 * permission/signing configurations fail closed. On API 30, knownSigner does not authorize
 * different-signer hosts; never weaken protection to make the service available.
 *
 * Before acquire, the host selects an independently audited implementation that guarantees
 * V1 acquire reserves ownership and quiesces without opening or starting native Ditto. A
 * version claim alone does not establish this policy. Persist a durable unresolved fence before
 * acquire or any other possible runtime side effect; a failed write blocks all such operations.
 * The existing V1 session Binder and positive generation identify the exact exclusive lease.
 * A transport session, generation alone, package version or capability claim is not a lease.
 * Missing, corrupt or lost fence state must not default to clean.
 *
 * Before prepare, the host persists a fresh cryptographically random 128-bit incarnation ID
 * bound to the exact authenticated connection and lease. It supplies a host-owned witness scoped
 * to that tuple. IDs use 32 lowercase hexadecimal characters; shape validation cannot verify
 * randomness or uniqueness. Prepare is asynchronous and returns PENDING only after scheduling;
 * it must not open native Ditto. The directly hosted dedicated worker calls register with its
 * lifetime Binder. The host authenticates the actual caller UID, package and current signer,
 * verifies the persisted tuple and live connection and lease, links that Binder to death, and
 * persists the witnessed grant before returning GRANTED. Death or invalidation racing with
 * grant must be serialized with the host's decision.
 *
 * The worker authenticates the host witness and links its Binder to death before any grant or
 * start. On host loss it closes local admission and requests process exit; it cannot clear host
 * uncertainty. The plugin persists its own unresolved fence, rechecks the exact live lease,
 * Binder and host grant, and revalidates under its local admission fence before any native open
 * or admission. All legacy and new start/data entrypoints must share this fence and serialize
 * admission against drain. Neither
 * Binder possession, claimed PID, ID nor a status reply authorizes another lease or incarnation.
 * Never hold ownership or admission locks over IPC; capture and revalidate after return.
 *
 * A matching repeat is idempotent only for the same live connection, lease, incarnation and
 * lifetime Binder, and prepare also requires the same witness Binder. Conflicting reuse is
 * rejected without side effects. VERSION_UNAVAILABLE is the only non-version bootstrap response.
 * Prepare returns PENDING when scheduled, UNCERTAIN on ambiguity, or a pre-effect rejection;
 * PENDING means scheduled, not started or ready. Register returns GRANTED only for the recorded
 * live grant, UNCERTAIN on ambiguity, or a pre-effect rejection. Status returns GRANTED,
 * PENDING, UNCERTAIN, REVOKED, NOT_FOUND or another explicit rejection without creating a grant.
 * Rejection of one invocation does not disprove effects from an earlier ambiguous invocation.
 * Lost or ambiguous replies, unknown results, timeout, death, invalidation
 * or storage failure retain the unresolved fence. A same-tuple retry can resolve uncertainty
 * only while the original witness, lease and Binder are live and the recorded grant state is
 * independently known; otherwise it stays uncertain. Register and status require the actual
 * authenticated worker caller and exact live tuple, not possession of its parameters. A status
 * query does not create a grant, prove shutdown or revoke in-flight work.
 *
 * GRANTED is not an atomic cross-process revocation barrier. Before replacement, the host closes
 * its admissions and drains its effects; the plugin closes every admission, drains its work and
 * terminates the dedicated runtime. A broker that survives worker exit orchestrates the separate
 * Ditto drain contract. A delivered death notification for the matching directly hosted remote
 * lifetime Binder establishes only that its hosting process went away. It counts as termination
 * of the runtime incarnation only if separately audited exclusive process placement, native
 * confinement and no-restart barriers are actually enforced. UID, PID and a Binder supplied by
 * the plugin do not by themselves attest Binder provenance or native confinement; PID can be
 * reused. Neither death nor a drain result proves host effects or remote writes completed.
 * Unknown side effects remain uncertain. The host independently completes its barrier and
 * confirms same-lease release before replacement; a lost release reply stays uncertain.
 *
 * A fresh Binder, generation, process, plugin-local clean record, NOT_FOUND, REVOKED, UNAVAILABLE,
 * Binder death or reboot does not by itself clear an older durable uncertainty fence. After observer loss,
 * storage reset or data clear, remain fenced absent a separately authenticated durable recovery
 * protocol or independently proven full shutdown plus a no-restart barrier. App-local storage
 * alone cannot provide rollback protection across reinstall/data clear; an external witness
 * would be needed. Community identity provisioning remains a separate existing workflow.
 */
object DittoLifetimeContractV1 {
    const val VERSION = 1
    const val VERSION_UNAVAILABLE = 0

    const val PLUGIN_PACKAGE = "com.weartak.plugin.ditto"
    const val SERVICE = "com.weartak.plugin.ditto.runtime.DittoIncarnationServiceV1"
    const val ACTION = "com.weartak.plugin.ditto.action.INCARNATION_V1"
    const val BIND_PERMISSION = "com.weartak.plugin.ditto.permission.BIND_DITTO_INCARNATION_V1"

    const val PENDING = 0
    const val GRANTED = 1
    const val UNCERTAIN = 2
    const val INVALID_ARGUMENT = 3
    const val UNAUTHORIZED = 4
    const val INACTIVE_LEASE = 5
    const val OPERATION_CONFLICT = 6
    const val NOT_FOUND = 7
    const val UNAVAILABLE = 8
    const val REVOKED = 9

    fun isValidIncarnationId(value: String?): Boolean =
        value != null && value.length == 32 && value.all { it in '0'..'9' || it in 'a'..'f' }

    fun isKnownResult(value: Int): Boolean = value in PENDING..REVOKED
}
