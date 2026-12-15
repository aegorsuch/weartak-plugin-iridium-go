# WearTAK Plugin SDK

## Purpose and Capabilities

Standalone Android library for the WearTAK plugin contracts, AIDL interfaces, parcelables, and validation helpers. The source is the `weartak-plugin-sdk` module from `PluginTemplate/`.

## Status

The repository contains v1/v2/v3 contracts and optional Binder extensions.
Forge CI is configured for unit tests, lint, and AAR assembly; this is not a
claim that a particular revision has passed CI or is approved for deployment.
GitHub rolling-release publishing is disabled, and no downloadable SDK release
endpoint is configured. Consumers must build a pinned canonical source revision.
See [Forge CI and rolling-release status](#forge-ci-and-rolling-release-status)
for publishing prerequisites and limitations.

## Point of Contacts

Maintainer and support contacts are not documented in this repository.

## Ports Required

No required network ports are documented for the SDK library itself. Its plugin
contracts use Android Binder/AIDL. Host and plugin transport requirements must
be established for each deployment; the SDK does not define those network ports.
Build dependency repositories and credential routing are documented under
[Reproducible consumer CI](#reproducible-consumer-ci).

## Equipment Required

Building requires a development machine with JDK 17 and Android SDK API 34.
Android Studio is optional; the Gradle wrapper supports command-line builds.
Running consumers requires a compatible WearTAK host and plugin environment;
specific required hardware is not documented here.

## Equipment Supported

The Android library declares minimum SDK API 30 and compile SDK API 34 in
`build.gradle.kts`. These settings do not establish device certification or
host compatibility. Supported watch models and a tested hardware matrix are not
documented. Consumers must honor the contract-version and capability negotiation
requirements below.

## Compilation

### Requirements

- JDK 17
- Android SDK with API 34

Open this directory as the project root in Android Studio, or build from the command line:

```bash
./gradlew assembleDebug assembleRelease
./gradlew testDebugUnitTest testReleaseUnitTest
```

The generated AARs are in `build/outputs/aar/`. The WearTAK plugin template consumes `weartak-plugin-sdk-debug.aar` and `weartak-plugin-sdk-release.aar` from its `app/libs/` directory. Copy the matching build artifact there when updating that template.

## Developer Notes

### Contract versions

- v1: base lifecycle, settings, UI, and host control.
- v2: plugin-to-host event families.
- v3: capability-negotiated host-to-plugin PCM streaming using bounded Binder batches.
- Optional v1 PKCS#12 staging capability on the v3 host control; versioned independently.
- Optional v1 typed server package capability (receive + host-owned export) on the v3 host control.
- Optional extensions negotiated through `PluginInitParcel.hostExtras`: MOPP/PPE control v1 and plugin route status v1.
- Optional host-owned LACE control v1, independently negotiated through `hostExtras`.
- Optional host-owned raw PPG stream v1, independently negotiated through `hostExtras`.
- Optional plugin-owned Ditto runtime endpoint v1, independently versioned with host-neutral ownership.
- Optional plugin-owned custom Ditto PDL provisioning control v1, independently versioned.

The v3 initializer is appended to the base AIDL surface so existing v1/v2 Binder transaction IDs remain unchanged. PCM subscriptions are idempotent, carry the original host chunk sequence and timestamps, and use the fixed WearTAK capture format advertised by `HostCapabilitiesV3Parcel`.

The v3 sources match upstream `WEARTAK-261` commit
`8f08374b69ed0dd0cfbffc22487a2e016a9abf72`. Consumers requiring v3 must not use
older SDK main-branch artifacts that omit this API.

### Optional raw PPG stream v1

`ppg.v1` is an additive contract; the SDK implements neither endpoint. A host
offers `PpgContractV1.EXTRA_VERSION` (int, exactly `VERSION`) and
`EXTRA_CONTROL` (`IPpgHostV1` Binder) in the existing initialization bundle.
Missing or unsupported versions or a missing control mean unavailable; do not
open a sensor directly as fallback. No existing parcel or Binder transaction
changes. Older hosts and plugins remain compatible.

The plugin calls `subscribe(subscriptionId, callback)` and
`unsubscribe(subscriptionId)` off the UI thread. IDs are nonempty,
case-sensitive ASCII `[A-Za-z0-9._-]`, at most `MAX_SUBSCRIPTION_ID_CHARS`,
and never reused during a connection. One subscription per authenticated
connection; duplicate subscribe with the same ID and callback is idempotent.
A different callback or ID while active returns `BUSY`. Unsubscribe of the
same ID is idempotent; an unknown ID returns `INVALID_REQUEST`. `OK` means
accepted, not that a sensor is sampling. Any other or unknown code is not
success. A callback may arrive before `subscribe` returns; install the ID and
callback before calling. The host retains retired IDs for the connection and
must impose a finite limit, returning `BUSY` when it cannot retain another.
A Binder failure leaves the operation's outcome unknown: fence the
connection and reconcile with the host rather than assume success or retry on
a new connection. Callbacks carry the ID so the plugin can discard late events.

The host authenticates the actual Binder caller, package, current signer and
connection on each call, binds the control to that connection, links callback
death, and revokes and stops its subscription on callback death, disconnect or
plugin disable. An ID or Binder alone is not authorization. The host owns the
sensor and all arbitration: starting waits for an active measurement cycle,
requested or active CRM suppresses new scheduled SpO2 cycles, and stop releases
the on-demand tracker without interrupting unrelated work. The plugin never
owns or operates the tracker. Disconnect and unsubscribe fence future delivery;
already queued callbacks may still arrive and must be ignored by the plugin.
Implementations must serialize state and batch delivery per subscription, send
an initial state before samples, and bound their queues. Callbacks are
synchronous: dispatch on a bounded worker, never under an ownership lock or
on the sensor thread. The receiver must return promptly and bound its own
queue. On overload, callback failure or loss, stop the stream and report an
error when possible; a failed callback cannot guarantee error delivery.

Samsung `PPG_ON_DEMAND` green samples use the existing core value converted from
integer to float, nominally 100 Hz. `PpgSampleV1` preserves each core emission,
including nullable raw values, source availability, worn flag, reason, callback
processing `SystemClock.uptimeMillis()` and wall-clock emission time in epoch
milliseconds. Neither time is a sensor acquisition timestamp. Preserve order
and emit each sensor datapoint once; do not forward the existing Core double
publication, interpolate or manufacture measurements. Distinct datapoints with
equal values or timestamps are not duplicates. Batch `sequence` starts at zero
and increases by one per subscription; a gap or out-of-order batch means the
plugin must stop processing and treat the stream as failed. Batches contain 1
through `MAX_SAMPLES_PER_BATCH` entries. Reasons are nullable and bounded by
`MAX_REASON_CHARS`; reject oversized values rather than truncate. `PpgStateV1`
reports IDLE, STARTING, SAMPLING, STOPPING, NOT_WORN, UNAVAILABLE or ERROR,
source and tri-state worn status. Unknown state, source or worn values must not
be treated as sampling or worn. Unavailable, not-worn and tracker errors must
be reported; no raw biometric data or reasons should be logged.

### Optional Ditto runtime v1

`com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeV1` is a separate
plugin-owned Binder interface; it does not extend the plugin lifecycle or define
ownership protocol types. Both hosts bind the explicit host-neutral runtime
component and action in `DittoRuntimeContract`, then acquire its exclusive
lease through `acquire(session, hostControl)`; `release(session, generation)`
ends it. The runtime service uses the contract's signature-level binding
permission. Hosts must verify the plugin
package and signer before binding; the plugin must verify calling UID, package
and signer against the authorized host on every call. The legacy Tracker-only
discovery endpoint remains separate but must share the same exclusive owner.
Absence or an unsupported version means unavailable, not readiness.
No database, query, credentials, or identity provisioning API is exposed here.

#### Optional custom PDL provisioning v1

`dittopdl.v1.IDittoPdlControlV1` is a separate plugin-owned service, not part of
the runtime API or one-time migration controls. This SDK supplies only the wire
contract; it does not implement or advertise the service. When implemented, the
plugin advertises `DittoPdlContractV1.STATUS_EXTRA_VERSION` in
`PluginStatusParcel.extras` as an `Int` equal to `1`. This optional discovery
hint is not proof that the service is available or trusted. If the extra is
absent, the host may instead probe the service directly; an incorrectly typed
or unknown advertised version fails closed. The host verifies the exact
component, action, package, current signer, and declared binding permission,
binds the service, opens a session, and requires `getVersion(session) == 1`.
An unbound, dead, missing, or untrusted service is unavailable. The service may
be available when Ditto is disabled; it must not enable Ditto to apply a
configuration. Discovery and binding do not prove the runtime is stopped: if
the controller is absent or unbound, the service must fail closed unless
process-wide ownership proves that no engine is running or uncertain.

The service uses its dedicated signature-level binding permission. The host
requests that permission; the plugin independently authenticates the actual
calling UID, host package and current signer on every call. For different
signers, Android 31+ known-signer configuration must explicitly identify the
authorized host certificate and be verified on device. Android 30 lacks that
mechanism; do not weaken the permission when signer eligibility cannot be
established. Verify permission grants, signer rotation, and installation order.
Binder possession, a status extra, or an operation ID is never authorization.

The host creates a fresh session Binder and calls `openSession`; the plugin
links it to death and binds it to the authenticated caller and live connection.
Every call rechecks the caller, session and connection. `getVersion` returns
`1` only for an authorized live session, otherwise `0`. `closeSession`, death
or connection replacement fences admission and effects. A replacement session
must not proceed while earlier admitted effects may still run; uncertain cleanup
is not proof of drain. `closeSession` must not silently cancel pending work.

`applyCustomPdl` admits one bounded operation at a time; it does not select
Community, reuse an inactive custom identity, or change enabled policy.
`ACCEPTED_PENDING` is admission only. The host generates a fresh unpredictable
operation ID, at most 128 strict UTF-8 bytes and without control characters.
The plugin reserves each ID once per session and rejects every duplicate with
`OPERATION_CONFLICT`, without dispatching it again or retaining credentials or
fingerprints for deduplication. Reconcile only through `getApplyStatus`.
Validate the encoded identity's nonempty size (at most 16,384 UTF-16 units)
and actual Ditto format and license before mutation; never truncate, log or
return identity data, fingerprints or secret-bearing diagnostics.

Status is correlated to the exact operation and contains no secret. `PENDING`
is not completion. `APPLIED` asserts that the exact identity and custom
selection were durably persisted and read back and that identity is confirmed
active in the current startup generation for the live session; it does not
assert peer connectivity. `SAVED_PENDING_ACTIVATION` means saved and read back
but not yet activated, including while disabled. `FAILED_SAVED` means saved
and read back but activation failed. `REJECTED` means no mutation occurred.
`UNCERTAIN` means commit, cleanup or startup outcome cannot be established;
it must not release a fence while effects might remain. `UNKNOWN` means no
reliable matching record, not proof of failure or permission to retry. Unknown
codes, lost replies, timeouts, dead Binder and process death are also uncertain.
Operation records are session-bound and may expire; neither a new session nor
status loss proves an old operation had no effect. If a previously confirmed
active identity is superseded or its current activation cannot be confirmed,
do not continue reporting it as `APPLIED`.

Implementations serialize local and managed writers, policy checks, persistence
and runtime transitions; they fence and drain affected work and must not restart
an engine when prior teardown is uncertain. Real cross-process authentication,
grants, persistence, lifecycle and recovery require verification before use.

The public SDK includes the unchanged `com.weartak.plugin.sdk.ditto.v1`
discovery and ownership wire types. `quiesceBundledEngine()` may return true
only after the bundled native Ditto instance and transport are closed and all
subscriptions and workers have terminated. A false or uncertain result must
deny the lease. Merely stopping synchronization is not sufficient. Acquisition
must fence all endpoints against the same owner; local fencing alone is not
proof of cross-host exclusion.

The separately versioned legacy community-identity control is also included in
the public SDK for host/plugin interoperability. `PluginInitParcel.hostExtras`
may carry its version and Binder only, never raw identity or credentials. The
host must authenticate the calling plugin and gate identity reads on the active
authorized lease; failed authorization or inactive sessions return the contract's
failure status without identity. Implementations enforce the existing 16,384
character encoded maximum and 65,536-byte decompressed maximum. The encoded
community identity contains key and license material and must never be logged.
This control is not part of the runtime data API.

#### Experimental lease-bound startup identity

`com.weartak.plugin.sdk.dittostartup.v1.IDittoStartupIdentityV1` is an additive,
host-owned control, separate from the runtime data API and legacy Community V1.
It is not implemented or advertised by this SDK. The host may offer its Binder
and exact version in `PluginInitParcel.hostExtras` only after authenticating the
plugin; Binder possession and the version do not authorize a read.

Each control is permanently bound to one authenticated connection, session
Binder and positive generation. Before each call, capture the actual Binder UID
and authenticate the package and current signer outside ownership locks; under
the revocation lock recheck that identity snapshot, connection, lease and gate.
After loading the selected identity, recheck before authorizing a response.
Package updates and Binder death are observed asynchronously. A dead, replaced,
stale or unauthorized caller must never receive identity.

`readStartup` accepts a positive, strictly increasing, never-reused read ID;
only one read may be outstanding per lease. Register it before loading data.
On success the Bundle contains only code, matching read ID, validated TAK UID,
encoded selected identity and a host-generated unpredictable 16-byte nonce,
unique to that read and bound to its lease and read ID. Fields and types are
`code` (int), `readId` (long), `uid` (string), `identity` (string) and `nonce`
(byte array). A failure contains only its code and no sensitive data.
The host rejects unavailable/placeholder UIDs, enforces the declared UTF-16
and strict UTF-8 bounds, the existing encoded and decompressed identity limits,
does not log any of them, and does not create new durable copies.
`isValidReadResult` checks response shape and bounds only; it cannot establish
authentication, an active lease, identity validity or nonce unpredictability.

`finishRead` requires the matching nonce and `USED` or `DISCARDED`. Call it only
after the original synchronous read returned and the bounded startup handoff
finished, or the result was discarded. Nonce possession demonstrates receipt
by the trusted caller, not honest use or erasure. Reject incorrect, reused or
stale nonces without changing any outstanding read. The plugin fences new local
uses first, then `beginDrain` closes host read admission without waiting.
`finalizeRevoke` returns `PENDING` until every issued response is acknowledged;
it succeeds only after the drain. Acknowledgment closes bookkeeping, not the
native engine. Host-originated revocation also requires confirmed plugin-side
fencing and drain. Do not hold ownership locks across Binder, package-manager,
identity loading or native calls. Lost replies or acknowledgments, timeout,
death, failed drain or uncertain shutdown retain the ownership fence; no
idempotent recovery from a lost acknowledgment is defined. Read IDs never wrap
or repeat within a lease. Host may retire a failed read without acknowledgment
only when it knows no sensitive response was issued. A lost reply or malformed
success, including a missing nonce, leaves the read uncertain; never retry it
as a clean read. Local fencing must serialize with startup side effects.

An already-authorized Binder reply may arrive after revocation or death is
observed and cannot be recalled. The plugin must revalidate its exact lease
before admitting any use and discard stale results; no callback or nonce proves
that copied bytes were erased. This protocol does not establish native teardown,
recovery, remote sender trust or permission to restart the bundled engine.
Real cross-process authorization, races, drain and teardown require verification
before this capability can be enabled.

#### Experimental selected PDL transfer

`com.weartak.plugin.sdk.pdltransfer.v1` is a separate, optional host-owned
control for migrating the selected COMMUNITY or CUSTOM source and its effective
encoded identity. It does not preserve inactive custom identity or enabled
state; complete migration requires the separate `pdlsnapshot.v1` control. It
is not implemented or advertised by the SDK. Only the
exact version and Binder may appear in `PluginInitParcel.hostExtras`; never put
the source, identity, transfer ID or nonce there. Binder possession is not
authorization. Authenticate the actual caller UID, package, current signer and
live transport session on every call, and fence the control on replacement or
death. Never log the identity, nonce, equality fingerprints or a result Bundle.

The plugin chooses a bounded immutable transfer ID. The host allows one
outstanding transfer per session and reads source and effective identity from
one consistent selection snapshot. A successful `read` Bundle contains only
`code` (int), `transferId` (string), `source` (int), `identity` (string) and
`nonce` (16-byte array). The nonce is cryptographically random, bound to that
transfer and exposed only in a successful response. A repeated read of the same
transfer in the same live session returns the same content and nonce while the
snapshot remains valid. Other transfers are busy. Failure Bundles contain only
`code`. Unknown codes, unexpected fields and malformed responses fail closed.
The identity limit is 16,384 UTF-16 units. Oversized values fail explicitly;
never truncate. Empty, invalid or expired CUSTOM selections are transferred
unchanged and must not silently fall back to COMMUNITY. Unknown stored source
values fail closed. Migration does not itself validate startup eligibility.

Before `acknowledge`, the plugin durably stages and reads back the complete
source, identity, transfer ID and nonce, without changing its prior confirmed
selection. The host checks the exact session, transfer, caller and nonce and
revalidates both source and effective identity against one serialized selection
update. All selection writers must participate in that serialization. The
host retains its originals. A successful acknowledgment confirms only this
point-in-time comparison; it does not prove plugin honesty, later revocation or
native shutdown. A same-session acknowledgment retry may report the prior
success only after authenticated current-state checks prove it still applies.
Lost replies, death, changed selection or any unprovable outcome remain
uncertain; keep staged data inactive and perform a fresh authenticated transfer
after reconnect. A separate lifecycle fence is required for subsequent host
selection changes. No ownership lock may be held across Binder or other IPC.

#### Experimental point operations

`com.weartak.plugin.sdk.point.v1` defines an optional, separate host control
and plugin callback for point upserts and deletes. The SDK implements neither
endpoint and does not advertise this protocol. The host may offer the exact
version and `IPointHostV1` Binder in `PluginInitParcel.hostExtras` using
`PointContractV1.EXTRA_VERSION` and `EXTRA_CONTROL`. The plugin registers an
`IPointEndpointV1` for the current host-issued transport session. Registration
and every operation require actual Binder UID, package, current signer and
connection checks; recheck the session before side effects. A Binder handle,
session ID, peer, owner or callsign supplied in a parcel is not authentication.
Close or replacement fences the control and callback. No existing V1 interface
or parcel layout changes.

Each operation carries a direction, kind, stable origin operation ID, owner,
point UID, original event time, canonical revision and optional peer and
callsign. Remote operations require the peer; local operations do not supply
one. The host maps the plugin's peer to its existing source namespace and
preserves local ownership. A remote delete removes only that source's copy and
must not remove a newer or locally owned point. The owner and peer are logical
attribution, not authenticated remote authority. Revision is the lowercase
SHA-256 of reconstructed canonical Ditto CoT, not necessarily the original
outbound XML. It may be absent only for a host-to-plugin upsert; its successful
result supplies the computed revision. A delete carries the original revision
and event time plus deletion time. Existing unpublished local deletes remain
local-only; published deletes require the original point record.

Payload kind and length are explicit. Upserts carry UTF-8 CoT up to 256 KiB;
host-to-plugin published deletes carry the point-specific original JSON record
up to 384 KiB; plugin-to-host deletes have no payload. A payload is sent via
the supplied file descriptor as exactly the declared number of bytes followed
by EOF, without a separate length prefix. Reject malformed, truncated, extra or
oversized data and validate the point-specific schema and metadata against the
decoded content; never truncate or log payloads. Receivers must use bounded
workers, deadlines and cancellation, own and close descriptors, and fence
transfers on connection death or session replacement. Senders must write
concurrently with synchronous calls rather than block the Binder or UI thread.

`LOCAL_PROCESSED` is not a durable commit or remote delivery.
`DURABLE_COMMITTED` may be returned only after the receiver actually commits
the mutation and same-operation deduplication atomically. `RETRYABLE`,
`REJECTED`, `UNKNOWN` and `LOCAL_POINT_PROTECTED` are distinct outcomes;
unknown codes and transport failures fail closed. Retry an uncertain operation
with the same ID and identical content; reject reuse of an ID for different
content. Do not clear durable pending work on local processing alone.
This contract does not implement persistence, replay, migration, reconciliation,
or native shutdown. Existing records and watermarks require a separately
verified point-specific migration and recovery before activation.

#### Experimental paired point cutover and readiness

`pointcutover.v1.IPointCutoverV1` exposes one session-bound paired snapshot and
an acknowledgement; `activation.v1.ITransportReadinessV1` separately promotes
that same preactivation registration. Each control is optional and independently
versioned, using its contract's version and Binder extras. Existing V1 interfaces
and parcel layouts are unchanged. Neither control is implemented by this SDK.

The point snapshot is a bounded, immutable, read-only regular file: `WTPAIR01`,
then big-endian unsigned version, local count and watermark count, followed by
sorted records. Each record contains a 64-byte lowercase hexadecimal key, a
big-endian unsigned JSON byte length and exact strict UTF-8 JSON. Per-store JSON
is limited to 8 MiB; local records to 4096 and 384 KiB each, watermarks to 8192,
and the complete frame to 17,612,820 bytes. Read metadata carries the exact
length, counts, SHA-256, transfer ID and nonce. Receivers must verify every
bound, type, record, order, digest and EOF, use bounded cancellable I/O and close
descriptors. Unrepresentable legacy strings fail closed, never get replaced.

Authenticate each call against the live binding, actual UID, package, signer,
callback and session; possession of an ID or Binder is not authorization. The
plugin durably imports and reads back both stores and a completion marker before
ACK. The host rechecks the complete original snapshots and persistent writer
fence, retains originals, and treats ACK as plugin attestation, not independent
proof. Lost replies, timeout, death or change remain uncertain.

Before native startup, negotiate a false-runtime registration and permit only
authenticated migration. Normal traffic stays unavailable. After migration and
startup, promotion revalidates the live binding, source and fence; it uses the
same session without replacing or resetting admission state. A lost promotion
reply requires admission closure and proven revoke/drain, not status-only
recovery. `cutover.v1.ICutoverCompletionV1` separately exposes authenticated
one-time migration state and completion. The host persists `PREPARED` with a
random 128-bit cutover ID, frozen snapshots and writer fences. After importing,
reading back and acknowledging PDL and paired points, the plugin persists an
immutable original migration receipt with that ID. The host revalidates the
binding, acknowledgements and frozen state, then persists `COMPLETED` before
confirming; a matching plugin receipt is an authenticated attestation, not
independent proof. A later binding must reconcile the completed ID against its
own intact receipt and obtain a binding-specific grant before promotion. It
must never reimport frozen data after completion; a missing or mismatched
receipt requires recovery. Lost commit replies require revoking and draining
the old attempt before reconciliation; state alone cannot prove drain or
promotion. Do not log IDs or identity data.

During one-time PDL migration the host durably freezes its legacy
identity writers and bundled runtime, retains original data and never falls
back to the bundled owner after the freeze. The separately negotiated
`pdlsnapshot.v1` dedicated migration control preserves enabled state, selected
source, Community identity and nullable retained custom identity in one frozen
snapshot; null and empty differ. Enabled is point-in-time only: host policy
remains authoritative and its latest revision must be reconciled before
promotion. The effective identity is derived without truncation or fallback
from those fields. This control does not replace live managed policy; never
transport identity data in generic messages. The plugin owns later identity
settings and local reconfiguration. It must retain its dirty recovery fence
and prohibit restart until its own shutdown is proven. Successful completion
of [Ditto 4.14.7 `close()`](https://software.ditto.live/android/Ditto/4.14.7/api-reference/ditto/live.ditto/-ditto/close.html)
shuts down Ditto and releases its resources, but app-owned work and admitted
calls must also drain. A void lifecycle stop, close invocation, exception or
timeout does not prove completion. The host separately revokes admission and
drains its admitted effects. Rollback or another owner requires a separately
verified shutdown protocol. Production remains disabled until authentication,
persistence, crash recovery and lifecycle behavior are implemented and verified.

#### Experimental host enable policy

`enablepolicy.v1` is an optional same-binding host control for the enabled
setting, not identity or command transport. The host remains authoritative for
local enable requests, phone management and Android managed updates. It
serializes lock checks and changes against a durable monotonic revision; managed
batch updates retain their distinct authority and unrelated settings. Existing
local-editor and privileged-command checks remain path-specific.

The plugin registers a death-linked callback before reading state. Its
notifications are lossy hints: resynchronize after reconnect and fail closed
when policy is unavailable. `ACCEPTED_PENDING` is host admission, not plugin
application; an ambiguous request has no promised idempotent retry. The plugin
fences and drains affected work and durably applies the latest revision before
reporting `APPLIED`. Stale reports cannot clear pending; `FAILED` remains for
that revision until successful application or a newer pending revision. Both
sides must fence admissions through policy transitions and reconstruct volatile
phone state before reopening.
This wire implements none of those guarantees; production remains gated.

#### Experimental migration broker retirement

`brokerretirement.v1` is an optional, independently negotiated host control for
retiring a migration-only preactivation binding. Authenticate the actual
caller, signer and live session; close admission and revoke the registration
before waiting for all admitted host migration and policy operations, deferred
effects and policy observer work to finish. Serialize retirement with
registration and promotion, reject stale calls, and do not hold transport locks
across the bounded drain. `RETIRED` attests only this host-side drain, not
already-sent replies or callbacks, plugin-side work or native shutdown. The
plugin must separately fence and drain its own calls and callbacks. An absent
control, non-`RETIRED` response, timeout, lost reply or death proves nothing;
retrying is not a promised recovery mechanism. The SDK implements none of
these guarantees.

#### Experimental bounded CoT stream

`cotstream.v1` is an optional independently negotiated wire schema on the same
promoted authenticated transport session; it does not implement a transport or
authorize CoT. It covers PLI, chat and alerts only; point mutations use the
separate typed point protocol. Credentials, enrollment, identity provisioning,
privileged commands, routes and unclassified content are excluded. Origin and
category must come from the trusted producer or collection and must be checked
against strict structural and semantic allowlists before side effects. Remote
peer and source fields are unverified attribution, not proof of authorship.
Host-local authority cannot be inferred from caller-supplied sender metadata.

Each message carries a stable ID, channel, origin, category, bounded metadata,
exact length and SHA-256. Attribution fields are limited to 512 UTF-16 units
and 1536 UTF-8 bytes; message and channel IDs are limited to 128 of each.
Host-to-plugin requires a deadline; plugin-to-host requires a peer and omits the
deadline. Reject unsupported metadata, malformed Unicode, direction mismatch,
and oversized input without truncation. Downstream support for wider attribution
has not been established.

The sender provides a fresh read-only regular-file descriptor at offset zero
for an immutable 1..262144-byte UTF-8 XML snapshot. The receiver verifies file
type and access mode, exact bounded length, digest, strict UTF-8, EOF and
authorized CoT semantics before side effects; use bounded cancellable work and
close descriptors on all paths. Atomically choose the negotiated inline or
stream route and reserve the same ID and capacity in shared accounting. A
matching duplicate cannot redeliver and does not imply completion; changed
metadata or digest is a conflict. `ADMITTED_VOLATILE` means queued locally,
`LOCAL_PROCESSED` means local processing completed; neither promises durability
or peer receipt. `CHANNEL_SUBMITTED` requires a confirmed local Ditto write and
shared delivery accounting.

Authenticate every call and registration against the actual Binder UID,
package, current signer, session, binding and callback. Register one endpoint
only, linked to death, without replacement or accounting reset; callbacks must
be ready before admission. On failed or uncertain registration, death, timeout
or lost reply, close admission, cancel and close descriptors, and prove both
directions drained before reuse or restart. Never blindly retry or fall back
after an ambiguous response. This schema does not provide authorization,
shared accounting, a retained producer outbox, restart recovery or drain proof;
production activation remains blocked until those are implemented and verified.

Every runtime method carries the session Binder; all except initial acquisition
also carry the generation returned by acquisition. On every call the plugin must
authenticate the actual Binder calling UID, package, and signer. After
acquisition it must also validate the caller against the current exclusive
owner and check the session Binder and generation against the active lease,
rejecting stale, revoked, dead, or non-owner callers. Never trust a
caller-supplied identity.
Validation and authorization must also apply to local-interface calls; establish
and document the UID boundary when deployed in-process.

`getStatus`, `start`, `stop`, `publishCot`, `sendChat`, `registerListener`, and
`unregisterListener` return `DittoRuntimeResultParcel`: `OK` includes a status
snapshot; failure codes carry no status or sensitive details. Unknown codes and
states are not success or readiness. `READY` alone indicates readiness; start
and stop acceptance need not mean the transition has completed. Calls are
synchronous: run off the UI thread, and treat Binder transport failure as an
unknown outcome rather than success or an automatic retry. Start/stop and
listener registration/removal are idempotent for the same active lease.
`STOPPED` is reported only after every runtime worker and transport has stopped
and the native Ditto instance is absent or `Ditto.close()` has succeeded. Close
failure, timeout, or any uncertain teardown must never be reported as `STOPPED`.
An ownership release result alone does not establish this runtime status.

CoT carries one complete XML event (including tracks); chat carries opaque
conversation and message IDs, text, and UTC epoch milliseconds. Implementations
must enforce `DittoRuntimeValidator` limits on both calls and callbacks, reject
invalid or oversized inputs with `INVALID_ARGUMENT`, and validate CoT and chat
domain semantics before use. Limits are UTF-8 bytes: CoT 32,700, chat text
16,384, each ID 128; empty/blank or malformed Unicode and negative timestamps
are invalid. These limits do not replace safe XML parsing. No payload, secret,
or credential logging is permitted.

At most eight listeners per lease; duplicate registration is idempotent and a
ninth distinct listener returns `LIMIT_EXCEEDED`. Implementations must bound
callback production and handle slow or dead recipients without unbounded queues.
Callbacks are one-way and carry the session and generation, so hosts must discard
stale or invalid payloads. Implementations must unregister on listener Binder
death or lease termination, stop the runtime and suppress further delivery when
the lease ends, and release lease-scoped resources. Already queued callbacks may
arrive after removal or revocation; recipients must verify the current lease.
Do not invoke callbacks while holding ownership locks.

### Draft Ditto drain v1

`com.weartak.plugin.sdk.dittodrain.v1.IDittoDrainV1` is a separate, draft
plugin-owned drain contract, independent of lifecycle and chat versions. Its
explicit service identifiers are draft only; binding permission and
implementation are not provided. Its dedicated permission requires verified
host-signer eligibility before activation. It binds a random operation ID
to the authenticated connection and live session/generation, and requires a
durable host fence before IPC. `DRAINED` is a plugin assertion, not proof by
the SDK. Lost replies, death, unsupported endpoints, and lost operation records
retain the uncertainty fence. No cross-restart recovery is defined; a new
session or generation cannot clear an old fence. See the contract for the
required admission, drain, authentication, and restart invariants.
Both host and plugin drain barriers must complete before replacement; the
plugin's `DRAINED` does not prove host callback or effect completion. A host
without the actual exclusive ownership lease cannot use this draft.

### Draft Ditto lifetime v1

`com.weartak.plugin.sdk.dittolifetime.v1` defines a separate, optional
incarnation broker and host witness. Before reserve-only V1 acquisition, the
host must authenticate and independently qualify the implementation and
persist its unresolved fence. The dedicated runtime registers a lifetime
Binder against the exact lease and host-issued incarnation before native open.
Version and grant claims alone prove neither process confinement nor native
quiescence. After observer loss or uncertain effects, no cross-restart recovery
is defined; keep the fence closed. The SDK supplies wire definitions, not the
service, permission, persistent fences, or runtime implementation. See
`DittoLifetimeContractV1` for the ordering and independent drain requirements.

### Optional PKCS#12 staging v1

`IWearTakPluginHostControlV3.getPkcs12ImportCapability()` advertises key
`com.weartak.plugin.sdk.pkcs12-stage`, API version `1`, payload limit (at most
32,700 bytes), stage lifetime (at most five minutes), and an endpoint obtained
with `getPkcs12ImportControlV1()`. Missing/unknown capability or old-host
transaction is unavailable; callers must not attempt the extension without an
exact supported key and version.

`IWearTakPkcs12ImportControlV1` exposes `stagePkcs12`, `requestReview`,
`getStatus`, and `cancel`. Stage accepts only PKCS#12 bytes plus a per-attempt
request ID; it never accepts a password or destination. `STAGED` confirms host
admission only. Only a separate wearer action may call `requestReview`; the host
owns password entry, certificate/identity/destination inspection, and final
explicit trust/save confirmation. There is deliberately no plugin apply method.
Status distinguishes `STAGED`, `REVIEW_PENDING`, `IN_REVIEW`, `REJECTED`,
`CANCELLED`, `EXPIRED`, and `APPLIED`; receipt or review request is never proof
that trust was applied.

All Binder methods are synchronous and have no callback thread. Call them off
the UI thread; `requestReview` must enqueue/launch host-owned UI and return
without waiting for wearer input. Host validates UID/package and active
authenticated session on every call, binds opaque one-use handles to that
origin, enforces replay/expiry checks, and wipes staged bytes/password on every
terminal state or caller/session death. Neither status nor logs may expose
credentials, private keys, or imported material. SDK `stage` wipes the supplied
byte array only after a structurally valid `STAGED` receipt; rejection and
transport exceptions preserve it. A transport exception leaves stage outcome unknown, so callers
must not automatically retry with a new request ID. Handles are opaque 128-bit
base64url tokens (22 characters); expiry uses device monotonic
`SystemClock.elapsedRealtime()` milliseconds. Calls are synchronous Binder
transactions: they have no SDK timeout or callback. Binder death surfaces as
`RemoteException`; callers must treat timeout/transport failure as an unknown
stage outcome, and use the known handle to query or cancel after a failed review
request.

### Optional server package v1

`IWearTakPluginHostControlV3.getServerPackageCapability()` advertises key
`com.weartak.plugin.sdk.server-package-stage`, API version `1`,
`maxPackageBytes` (at most 32,700, one Nearby frame), stage/export lifetimes
(at most five minutes), and `supportsReceive`/`supportsExport`; the endpoint
comes from `getServerPackageControlV1()`. Absent, unknown, or old-host results
are unsupported.

`ServerPackageCodec` (`encode`, `decode`, `validate`) is the single canonical
`ServerPackageV1` format used by plugin and host: `"WTSP"`, version byte `1`,
then `u8 tag | u16 big-endian length | value` records. Tags 1..7 are required
once, in order: name (UTF-8 1..128 bytes, no controls/format chars or outer
whitespace), host (lowercase DNS name, IPv4 or bracketless IPv6 literal, at most
253 chars; no scheme/port/path/userinfo/query), CoT port (u16 1..65535,
typically 8089), protocol (u8 `1`=TLS only; no TCP/plaintext downgrade), trust
mode (`1` public CA, no certificates; `2` private CA), identity mode (`1`
receiver enrollment with a fresh key on fixed port 8446, `2` admin PKCS#12 staged
separately through PKCS#12 v1, `3` shared event identity), and sensitive flags
(bit 0 client identity, bit 1 shared credentials). Tag 8 holds 0..4 distinct
DER X.509 CA certificates (each at most 8 KiB, basic constraints CA). Optional
tags then follow, strictly ascending: 9 client PKCS#12, 10 its password, 11
username, 12 password. Flags must exactly match present pairs; identity `3`
requires bit 0, other modes forbid it. Unknown/duplicate/out-of-order tags,
trailing data, settings over 1 KiB, and totals over 32,700 bytes are rejected.
`ServerPackage` byte fields are owner-held and wiped by `wipe()`.

Sender export: an explicit foreground tap calls `requestExport(requestId)`;
`PENDING` only means the host picker is open. The host chooses one configured
server and shows a separate opt-in for each sensitive item. It refuses
non-exportable, managed, or oversized material, and it never exports device UID,
callsign, or device-specific settings. `getExportStatus` reports `PENDING`,
`READY`, `TAKEN`, `CANCELLED`, `EXPIRED`, or `REJECTED` with
`ServerPackageExportReason`. `takeExport` releases bytes once. `cancelExport`
wipes them.

Receiver: `stageServerPackage` shares the PKCS#12 v1 stage, review, status, and
cancel lifecycle. `APPLIED` means the host saved the configuration after
explicit wearer confirmation. `ENROLLED`, `CONNECTED`, and `NETWORK_FAILED`
report later network outcomes separately. There is no plugin apply method.
Sensitive fields have no independent app-layer encryption in v1: they rely on the
Nearby Connections UKEY2-encrypted connection plus mutual code confirmation and
receiver acceptance, with memory-only handling. Never log, persist, or display
secret values.

### Optional HAIL authorization coordination v1

`hailauth.v1` is an additive, same-binding side-Binder contract. Hosts advertise
`EXTRA_VERSION`, a fresh unpredictable 16-byte `EXTRA_NONCE`, and the host
control Binder in `PluginInitParcel.hostExtras`; plugins return the same version
and nonce and their control Binder in `PluginStatusParcel.extras`. The nonce is
freshness metadata, not a credential. Both sides authenticate actual Binder UID,
package, current signer and live binding on every call; reject absent, malformed
or unsupported peers. Never put telemetry or identity data in this contract.

Each new binding starts fenced, with positive plugin generation and core
generation zero / core policy unavailable. The first authenticated core notice
must carry a fresh positive generation and unavailable policy; a later notice
supplies the actual policy. Generations never wrap or get reused within a
binding. Equal-generation equal-policy notices are idempotent and do not echo
invalidation; stale or conflicting notices are rejected. Exhaustion, death,
failure and ambiguous results fail closed.

On plugin-side change the plugin fences and increments its generation before
dispatching synchronous `IHailAuthHostV1.invalidate` on a separate worker,
outside locks. Host validates the caller and fences before returning `OK`.
This confirms only host admission fencing, not completed work. On a core change,
host fences and increments its generation before `reportCorePolicy`; plugin
fences before returning. A timeout or lost response never proves either fence or
drain; late replies must be checked against nonce, generations and current Binder.
No locks may be held across IPC.

Host calls `ackHostDrain` only after all older affected host workers and queued
output, including final irreversible sink handoffs, actually complete or are
fenced. `readBarrier` reports `DRAINED` only for the current tuple after that
ACK and completion of all older affected plugin workers. Stale ACKs never clear
a newer barrier; cancellation or timeout alone is not completion. Barrier status
does not authorize collection or imply remote delivery. Completed bilateral
drain is the revocation boundary: bytes already handed off cannot be recalled.
Host must recheck policy, binding and tuple at PLI admission and final sinks.
PLI snapshot extras carry the nonce and both generation keys; preserve the
existing PLI request ID. Validate the tuple again on return. The SDK supplies
metadata and shape checks, not authentication, policy enforcement or draining.
Existing PLI ABI and legacy bridge remain unchanged; unsupported peers must
not use this contract as a fallback authorization.

### Optional PLI detail provider v1

The host may advertise this independently versioned extension in
`PluginInitParcel.hostExtras` with `com.weartak.plugin.pli.version` (Int `1`).
`PliDetailContractV1.hostSupportsPliDetails(hostExtras)` checks that exact
version. The host calls the appended `IWearTakPlugin.buildPliDetails(Bundle
snapshot)` directly on the already-bound plugin service; no callback Binder is
registered or forwarded. The method is appended after `initializePluginV3`,
preserving all existing AIDL transaction IDs. It is wire-compatible with old
hosts/plugins that do not call/implement the new transaction, but adding it to
the AIDL makes existing `IWearTakPlugin.Stub` implementations source-incompatible
until they implement it when rebuilt. Rebuilt plugin integrations must implement
the method. The host must handle an unsupported transaction from an older plugin
by continuing ordinary PLI processing without retrying the PLI request.

The request snapshot Bundle has these keys:

| Key | Type | Meaning |
| --- | --- | --- |
| `requestId` | String | Request identifier |
| `eventTimeMillis` | Long | PLI event time, Unix epoch milliseconds |
| `deviceUid` | String | Device CoT UID |
| `callsign` | String | Device callsign |
| `physioSampleTimeMillis` | Long | Host physio snapshot capture time, Unix epoch milliseconds; not individual vital acquisition time |
| `activeManualEmergency` | Boolean | Whether manual emergency is active |
| `heartRateBpm` | Int | Optional; absent if unavailable |
| `skinTemperatureF` | Float | Optional; Fahrenheit, absent if unavailable |
| `ageYears` | Int | Optional; absent if unavailable |
| `weightKg` | Int | Optional; absent if unavailable |
| `managedHailEnabled` | Boolean | Optional host-managed override; absent when policy is released |

`PliSnapshotV1.fromBundle` checks presence and types; it does not establish
freshness or clinical validity. Combat ID belongs to the plugin, not this
snapshot. A true `managedHailEnabled` overrides the plugin's local toggle; the
host skips the provider when managed policy is false. When the key is absent,
the plugin preserves its local standalone choice. The result Bundle has `status` (Int): `OK=0`, `DISABLED=1`,
`UNLICENSED=2`, or `ERROR=3`. Only `OK` carries `details`, an
`ArrayList<Bundle>`; each detail contains `tag` (String), `attributes`
(Bundle with String values only), and optional `text` (String).
`PliDetailV1` and `PliDetailContractV1.providerResult` construct this shape.
These are structured values, never XML; the host must validate allowed and
reserved tags, names, attributes and XML scalars, then escape values itself.
The host may reject invalid or oversized responses and discard late results.
Providers must not send credentials, license keys, or other secrets in details.
Neither this extension nor these helpers define credential migration.

Include the generated `com.weartak.plugin.sdk.pli.v1` classes once per APK from
the public SDK; do not duplicate them in a host-services artifact. Plugin and
host must use compatible pinned SDK revisions. These APIs alone do not add host
support or guarantee an optional plugin is installed or enabled.

### Hosted main UI actions

Plugins advertise `PluginCapabilitiesParcel.hostedMainUi` and return cards from
`IWearTakPlugin.getMainUiSchema()`. Keep feature UI inside its host plugin page;
the SDK has no menu-entry registration API. Host discovery and menu routing remain
host responsibilities.

`MainUiCardTypes.ACTION` (`"ACTION"`) adds a button to that page without changing
AIDL or parcel layouts. Original v1 hosts only guarantee `STATUS` and
`KEY_VALUE_LIST`; update the host renderer before publishing ACTION cards. There
is no dedicated ACTION capability negotiation flag. Strict schema validation in
this SDK accepts ACTION and validates its content even outside strict mode.

Each card needs a unique nonblank `cardId` and nonblank `title`. ACTION `content`
uses these exact keys:

| Key | Type | Requirement |
| --- | --- | --- |
| `actionId` | String | Required, nonblank, at most 128 UTF-8 bytes |
| `actionLabel` | String | Required, nonblank, at most 256 UTF-8 bytes |
| `enabled` | Boolean | Optional; defaults to `true` |
| `actionArgsJson` | String | Optional; empty/omitted means empty arguments; otherwise JSON object with string values only |
| `actionPresentation` | String | Optional; `TEXT` (default) or `ICON` |
| `actionIcon` | String | `NOTE`, `BLOODHOUND`, `STOP`, `TARGET`, or `BACK`; required for `ICON`, forbidden for `TEXT` |
| `actionPlacement` | String | Optional; `BODY` (default) or `HEADER_END` |
| `actionGroup` | String | Optional nonblank string, at most 128 UTF-8 bytes; only allowed for `BODY` `ICON` actions |
| `showTitle` | Boolean | Optional; defaults to `true`; must be `false` for `ICON` |

Unknown keys, wrong types (including explicit nulls), unknown/case-mismatched
enum values, and invalid combinations are rejected. `TEXT` requires `BODY`
placement without an icon or group; it may suppress its title. `HEADER_END`
requires `ICON`, `BACK`, `showTitle=false`, and no group. At most one
`HEADER_END` action is allowed per schema, even if disabled. Titles remain
mandatory semantic text when hidden; `actionLabel` remains mandatory and is the
accessibility label for icon actions.

Hosts render their own NOTE/BLOODHOUND/STOP/TARGET/BACK assets, not plugin-provided
images. `BLOODHOUND` means the WearTAK Bloodhound icon, not dog paws. `STOP`
means the WearTAK stop icon for an active incident Bloodhound action; only
`BODY` `ICON` placement is allowed. Operational state and stopping remain
host-owned; the icon adds no state or dispatch behavior. Body icons
with the same nonblank group share an icon-only action row; group identity is
scoped to the schema. `HEADER_END` places Back at the top-right of the page,
not in the body. Hidden titles must not create a title row or text button.
Hosts advertise Int `1` (`MainUiActionContract.PRESENTATION_VERSION`) in
`PluginInitParcel.hostExtras` under
`MainUiActionContract.HOST_PRESENTATION_VERSION_KEY`
(`"com.weartak.hostedUi.actionPresentationVersion"`). Plugins must verify an
actual Int of at least `1` before emitting presentation metadata. Missing,
wrong-typed, or older values require legacy `createContent` output: exactly
`actionId`, `actionLabel`, `enabled`, and `actionArgsJson`. This handshake uses
the existing Bundle; it does not alter AIDL/parcel layouts.

JSON text is limited to 2048 UTF-8 bytes. Decoded arguments follow Bundle limits:
at most 64 keys, keys at most 64 characters, string values at most 2048 UTF-8 bytes.
Null, numeric, Boolean, array, and nested-object argument values are invalid.
All cards retain the existing 16-card schema limit and content Bundle limits.

```kotlin
val refresh = MainUiCardParcel(
    cardType = MainUiCardTypes.ACTION,
    cardId = "refresh",
    title = "Connection",
    content = MainUiActionContract.createContent(
        actionId = "gotenna.refresh",
        actionLabel = "Refresh",
    ),
)
```

The original `createContent(actionId, actionLabel, enabled, args)` API,
including its Kotlin default-argument JVM entry point, is unchanged.
Use the new helper for presentation:

```kotlin
val bloodhound = MainUiCardParcel(
    cardType = MainUiCardTypes.ACTION,
    cardId = "incident-bloodhound",
    title = "Bloodhound",
    content = MainUiActionContract.createPresentedContent(
        actionId = "takcad.bloodhound",
        actionLabel = "Bloodhound incident",
        actionPresentation = MainUiActionContract.ICON,
        actionIcon = MainUiActionContract.BLOODHOUND,
        actionGroup = "incident-actions",
        showTitle = false,
        args = mapOf("incidentId" to incidentId),
    ),
)
val backContent = MainUiActionContract.createPresentedContent(
    actionId = "takcad.back",
    actionLabel = "Back",
    actionPresentation = MainUiActionContract.ICON,
    actionIcon = MainUiActionContract.BACK,
    actionPlacement = MainUiActionContract.HEADER_END,
    showTitle = false,
)
```

`MainUiActionContract.parseContent(content)` returns a typed `Action` through
`ContractValidationResult`; invalid shapes produce explicit issues. Hosts must
render text or icon presentation, honor title visibility and `enabled`, and
only on an explicit enabled-button tap
call `invokeMainUiAction(action.actionId, action.args)` on that plugin's Binder.
Rendering or refreshing schemas must never dispatch actions. No intents or
activity launches are part of this contract. Plugins must validate supported
action IDs and arguments themselves. IDs such as `gotenna.refresh` and
`takcad.refresh` are plugin-defined, not SDK-reserved.

Plugins notify `onPluginMainUiSchemaChanged()` when card declarations change and
`onPluginMainUiStateChanged()` when state changes. Existing STATUS/KEY_VALUE_LIST
content keys and state-to-card binding conventions are not specified by this
SDK; do not infer them from ACTION.

Secret text input is unsupported. Never put tokens or credentials in schema,
state, action arguments, logs, or host persistence. A secure input contract needs
separate design; ACTION does not provide one.

After SDK changes, rebuild both AAR variants and update matching consumers in the
host and each plugin/template; copying an AAR alone does not add renderer support.

### Reproducible consumer CI

The source repository is
`https://git.tak.gov/weartak-plugins/weartak-plugin-sdk.git`. Consumer CI should
check out an explicitly pinned SDK commit with its configured repository access,
then run these tasks in that checkout using JDK 17 and Android SDK API 34:

```powershell
.\gradlew.bat testDebugUnitTest testReleaseUnitTest assembleDebug assembleRelease
```

Set `ANDROID_HOME` to the installed SDK location. On non-Windows runners use
`./gradlew` with the same tasks. Copy the generated debug and release AARs into
the consumer's corresponding library inputs before building that consumer.
Fail explicitly when source access, the pinned revision, or either artifact is
unavailable; do not silently use older template AARs. Workspace-local AAR paths
are development inputs, not reproducible CI dependencies.

Both Gradle plugin and library dependency resolution prefer
`https://artifacts.tak.gov/artifactory/maven-release` when a complete read-only
credential pair is available. Username and password are chosen independently
from the first nonblank environment value in these orders:

| Username | Password |
| --- | --- |
| `ARTIFACTORY_CONSUME_USER` | `ARTIFACTORY_CONSUME_PASSWORD` |
| `ARTIFACTORY_USER` | `ARTIFACTORY_PASSWORD` |
| `TAK_USERNAME` | `TAK_PASSWORD` |

Missing/blank values are skipped; partially configured credentials do not
enable the private repository. Google, Maven Central, and the Gradle plugin
portal remain public fallbacks in their existing scopes. Configuration logs
only credential-presence and routing booleans, never values. Forge CI includes
`devsecops/gitlab-ci-common`'s `/template/artifactory_token_service.yml` and
uses `.artifactory_service_create_token_bash` for its root JDK image. Each Gradle
job exchanges its job identity for a runtime Artifactory token before setup,
then supplies `ARTIFACTORY_USER` and `ARTIFACTORY_PASSWORD` to the build. No
launcher repository init script is installed: that would conflict with
`FAIL_ON_PROJECT_REPOS`. This repository does not create static secrets,
variables, or relax credential protections. If token exchange requires a user
login, sign into `https://artifacts.tak.gov` once as the pipeline user and retry.
Robolectric test JVMs use the same paired repository configuration because
their Android-jar downloads bypass Gradle's dependency repositories.
Without that pair, public resolution remains subject to upstream rate limits.

Run `bash gradle/tests/repository-routing.sh` to exercise the actual settings
offline against eight synthetic credential cases, including alias precedence,
whitespace, partial pairs and mixed aliases in both scopes. The test substitutes
an empty root build without Android/dependency resolution; no private service
is contacted and no real credential is used. Forge CI runs this matrix before
the Android verification tasks.

This repository does not configure Maven publication or a release artifact
download endpoint. A consumer using downloaded AARs instead must supply a real
published artifact URL and verified SHA-256 for each variant. Uncommitted SDK
changes cannot be acquired from a pinned remote revision.

### Signing

An Android library cannot use the plugin template's APK `signingConfigs`. The optional `signDebugAar` and `signReleaseAar` tasks use the same keystore values to JAR-sign the outer AAR. They create `*-signed.aar` beside the standard AAR; ordinary builds do not need signing credentials.

Set these environment variables for CI or local builds:

| Debug | Release |
| --- | --- |
| `WEARTAK_DEBUG_KEYSTORE_FILE` | `WEARTAK_RELEASE_KEYSTORE_FILE` |
| `WEARTAK_DEBUG_STORE_PASSWORD` | `WEARTAK_RELEASE_STORE_PASSWORD` |
| `WEARTAK_DEBUG_KEY_ALIAS` | `WEARTAK_RELEASE_KEY_ALIAS` |
| `WEARTAK_DEBUG_KEY_PASSWORD` | `WEARTAK_RELEASE_KEY_PASSWORD` |

Alternatively, put `DEBUG_*` and `RELEASE_*` keys with the same suffixes in a root-level `signing.properties` file, as in the plugin template. Environment variables take precedence. Keystore paths are relative to this project unless absolute. Keep `signing.properties` and keystores out of version control.

```bash
./gradlew signReleaseAar
jarsigner -verify build/outputs/aar/weartak-plugin-sdk-release-signed.aar
```

A JAR signature on an AAR can be verified as an archive signature. Android does not use it as an APK install signature; plugins still need the template's APK signing when packaged.

### Forge CI and rolling-release status

`.gitlab-ci.yml` runs on branch pushes, merge requests, and manually started
branch pipelines. Push pipelines are suppressed when an open merge request
already supplies its pipeline. Each pipeline uses JDK 17, checksum-verified
Android command-line tools, API 34, and Build Tools 34.0.0 to run both variants'
unit tests, lint, and AAR assembly. Missing or empty AAR outputs fail the job.
JUnit, test HTML, and lint reports are retained for 14 days, including on failure.
Unsigned AARs are built for validation only and are not uploaded as job artifacts.
No signing credentials are required, and Maven/dependency publication is unchanged.

Forge project `weartak-plugins/weartak-plugin-sdk` has CI and shared runners
enabled, with the default CI configuration path. The job explicitly targets the
online `linux-canary` x86-64 Linux runner; the untagged Linux runner reported
ARM64 during inspection. Keep this tag aligned with an available x86-64 Linux
container runner. Android host build tools do not support ARM64 Linux.

**GitHub rolling-release publishing is disabled.** Inspection found no
project-level CI variables. The existing `signReleaseAar` task signs but does
not verify signer identity or reject partially signed archives. Plain
`jarsigner -verify` alone is not a trusted-signer gate, and signing support does
not prove that release credentials or inherited variables are correctly configured.

Before enabling a publisher, an authorized maintainer must:

- Supply the four existing `WEARTAK_RELEASE_*` values through protected Forge
  variables, with the keystore supplied as a file variable. Keep passwords masked
  and restrict credentials to protected `main` pipelines, never merge requests.
- Establish an independently confirmed release certificate SHA-256 fingerprint
  or truststore and implement fail-closed archive verification: verify every
  payload entry, reject unsigned/tampered entries, require the expected signer,
  and define certificate validity/trust policy. Add positive and negative tests
  covering unsigned, tampered, partially signed, and wrong-signer AARs.
- Provide a protected, masked GitHub credential restricted to contents/releases
  write access on **`aegorsuch/weartak-plugin-sdk` only**. No company repository
  may be targeted. No credentials or Forge variables were created by this change.
- Choose and document the fixed rolling-release tag. Gate publishing on a
  successful canonical Forge protected-`main` pipeline, serialize updates, and
  reject stale pipelines so older builds cannot replace newer release assets.
- Build `signReleaseAar` only after successful tests/lint, verify that exact
  `weartak-plugin-sdk-release-signed.aar`, and transfer only that verified AAR
  plus its SHA-256 and Forge source/pipeline provenance. Never rebuild or select
  artifacts via broad globs in the upload job. Update the personal mirror/tag
  to the corresponding source commit before updating its fixed release.

Until these prerequisites are established, there is no release job, GitHub
write operation, or downloadable SDK release endpoint. Consumers must continue
using the pinned-source build procedure above.

### Optional LACE control v1

`com.weartak.plugin.sdk.lace.aidl.ILaceControlV1` is an additive synchronous,
host-implemented extension, not an implementation in the SDK. A host advertises
Boolean `true` under `LaceContract.EXTRA_CAPABILITY` (`laceV1`) and its Binder
under `EXTRA_CONTROL` (`laceControlV1`) in `PluginInitParcel.hostExtras`. Both
are required; missing capability, incompatible replies and Binder failures are
unavailable, never successful defaults. Calls must run off the UI thread.

The host authenticates the actual Binder UID, package, current signer and active
compatible connection on every call, including reads; Binder possession is not
authorization. Revocation ends access. The host owns persistence and outbound
self-marker CoT remarks; the plugin owns its editing UI. No chat fallback.

| Call | Meaning |
| --- | --- |
| `read()` | Return the authoritative snapshot. |
| `save(expectedRevision, mutationId, report)` | Persist the full report and host-assigned timestamp, and activate it. |
| `reset(expectedRevision, mutationId)` | Clear report and timestamp and deactivate it. |
| `setActive(expectedRevision, mutationId, active)` | Change reporting preference without changing saved report or timestamp; activation requires a saved report. |

`LaceReportParcel` carries `liquid`, `ammo`, `casualty`, `equipment` statuses
(`GREEN`, `YELLOW`, `RED`, `BLACK`); `urgentWia`, `priorityWia`, `routineWia`,
`kia` counts (0..99); and nullable `liquidNeeds`, `ammoDetails`,
`equipmentNotes`. Each note is at most 512 UTF-16 code units, with well-formed
Unicode, no ISO controls or U+FFFE/U+FFFF. Punctuation is allowed and the host
must escape text for XML. Null and empty notes both mean no note downstream.
`LaceContract.isValidReport`, `isValidNote` and `isValidMutationId` provide
shared input validation; the host must validate independently at its boundary.

`LaceStateParcel` has a nonnegative durable `revision`, nullable `report` and
`savedAtEpochMillis`, retained `active`, host-computed `contributing`, and
nullable `lastMutationId`. Contributing requires an active saved report and an
installed, enabled, verified compatible plugin; transient Binder reconnection
alone does not suppress reporting. Plugin disable or removal suppresses
reporting without deleting saved data.

`LaceResultParcel(accepted, code, state)` codes are `OK=0`,
`REVISION_CONFLICT=1`, `INVALID_REQUEST=2`, `UNAUTHORIZED=3`,
`INACTIVE_SESSION=4`, and `PERSISTENCE_FAILED=5`. Success requires `accepted`,
`OK`, and a nonnull authoritative snapshot; failure requires `accepted=false`.
Conflict may include current state; authorization failures must not disclose it.
Unknown codes or contradictory result shapes are protocol errors.

Writes require a nonnegative expected revision and a mutation ID of 1..128
ASCII characters from `[A-Za-z0-9._-]`. The host serializes all writes, compares
revision and durably persists report, timestamp, active state, revision and
mutation identity together before acknowledging. Increment revision for each
new successful mutation, never wrap it. Storage failure must not emit or
acknowledge uncommitted state. An identical retry of the last successful
mutation, including operation, expected revision and payload, is recognized
before CAS without repeating effects; reuse of that ID for another request is
invalid. A stale revision conflicts. A lost reply is uncertain: read and
reconcile `lastMutationId`; do not blindly replay after disconnect or conflict.
Refresh and require a new explicit action with a fresh ID. Host integration must
verify authentication, durability, idempotency, XML escaping and reporting.

This repository has no downloadable SDK AAR release endpoint. Both host and
plugin consumers must use the existing pinned canonical source-build process
for matching debug and release variants; do not silently use older AARs.

### Optional MOPP/PPE control v1

`com.weartak.plugin.sdk.mopp.aidl.IMoppPpeControlV1` is an independent,
host-implemented synchronous Binder extension. No existing AIDL method,
transaction order, API version, capability parcel, or parcel layout changes.
An implementing host puts Boolean `true` under
`MoppPpeContract.EXTRA_CAPABILITY` (`"moppPpeV1"`) and the control's Binder under
`MoppPpeContract.EXTRA_CONTROL` (`"moppPpeControlV1"`) in the existing
`PluginInitParcel.hostExtras`. Both are required. Older hosts/plugins omit or
ignore these Bundle entries; clients must treat missing support, dead Binder,
and incompatible responses as unavailable, never as a successful default state.

The plugin owns its native screen and immediate-save buttons. The host owns
durable state and all CoT/Ditto/Companion transport. The host must authorize the
calling UID against the currently active compatible plugin binding on **every**
call, including reads; possessing an old Binder is not authorization. Revoke
access when the binding ends. An absent/incompatible plugin stops operational
reporting without deleting saved selection, timestamp, or enable preference.

| Call | Meaning |
| --- | --- |
| `read()` | Return current authoritative persisted snapshot, without mutation. |
| `save(expectedRevision, mutationId, selection)` | Persist explicit posture tap and host-assigned timestamp, then acknowledge. |
| `setEnabled(expectedRevision, mutationId, enabled)` | Persist enable preference without changing saved posture/time. |

`MoppPpeStateParcel` contains:

| Field | Semantics |
| --- | --- |
| `revision: Long` | Nonnegative host-owned durable revision, shared by save and enable writes. |
| `selection: String?` | Null means never saved; allowed saved values are `"none"`, `"0"` through `"4"`. Explicit `"none"` is a real saved posture, not missing state. |
| `savedAtEpochMillis: Long?` | UTC epoch milliseconds; null means never saved or legacy saved time unknown. Preserve legacy unknown time until an explicit save. |
| `enabled: Boolean` | Retained user enable preference, not effective reporting availability. |
| `contributing: Boolean` | Effective operational reporting availability, computed by host from compatibility, active binding, saved posture, and enable state. Not a client-writable setting. |
| `lastMutationId: String?` | Last durably acknowledged mutation identity; null for legacy/unmodified state. |

`MoppPpeResultParcel(accepted, code, state)` uses `MoppPpeResultCode`:
`OK=0`, `REVISION_CONFLICT=1`, `INVALID_REQUEST=2`, `UNAUTHORIZED=3`,
`INACTIVE_SESSION=4`, `PERSISTENCE_FAILED=5`. Success requires `accepted=true`,
`code=OK`, and a nonnull authoritative snapshot. Failure requires
`accepted=false`; a conflict can include current state, but denial must not
disclose it. Unknown codes or contradictory result shapes are protocol errors.
Binder/transport exceptions are errors, never acknowledgements.

Host implementation obligations:

- Validate nonnegative expected revision, nonblank mutation identity and allowed
  posture before writes. Bound untrusted strings before persistence. Reject
  malformed requests explicitly; null AIDL inputs are invalid.
- Serialize save and enable operations against the same revision. Compare and
  persist atomically; increment revision only on a successful new mutation.
  Return `REVISION_CONFLICT` for stale writes. Do not wrap revision on overflow.
- Persist selection/time/enable/revision/mutation identity as one transaction
  before returning `OK`. Storage failure returns `PERSISTENCE_FAILED` without
  reporting an uncommitted state or dispatching it operationally.
- Assign time only on an explicit successful save, including a same-posture tap.
  Reads, reconnects, initialization, enable changes, and failure paths must not
  invent or refresh timestamps.
- Recognize an identical repeat of the last successful mutation before CAS so
  it cannot increment revision, refresh time, or repeat operational side effects.
  Reusing that identity for a different operation/payload is `INVALID_REQUEST`.
  Reconcile a lost acknowledgement by reading `lastMutationId`; clients must not
  automatically replay writes after disconnect/conflict. Refresh first and
  require a new explicit user action with a fresh identity.

SDK tests exercise generated remote-proxy transactions, typed parcel roundtrips,
nullable/legacy states, every failure code, disconnected transport, and extension
discovery through unchanged initialization. Host integration tests must establish
authorization, durable atomicity, conflict/idempotency and transport gating;
these cannot be enforced by parcel definitions alone.

Consumers must pin a merged canonical Forge source commit and run the existing
source-build CI path for **both** variants. Record source SHA, successful Forge
pipeline, task invocation and SHA-256 for each local AAR input. Local hashes
identify those exact files, not a promise of byte-identical cross-platform
builds. This extension does not enable unsigned AAR job downloads or releases.

### Optional plugin route status v1

`com.weartak.plugin.sdk.routestatus.aidl.IPluginRouteStatusControlV1` lets a
plugin that provides a network route/transport (for example a Meshtastic
radio link) push live connection status to the host, for display in Network
Preferences and the home connection-status indicator. It is an independent,
host-implemented synchronous Binder extension: no existing AIDL method,
transaction order, API version, capability parcel, or parcel layout changes.

An implementing host puts Boolean `true` under
`RouteStatusContract.EXTRA_CAPABILITY` (`"routeStatusV1"`) and the control's
Binder under `RouteStatusContract.EXTRA_CONTROL` (`"routeStatusControlV1"`) in
the existing `PluginInitParcel.hostExtras`. Both are required. Older hosts omit
them; older plugins ignore them.

| Call | Meaning |
| --- | --- |
| `getContractVersion()` | Returns `RouteStatusContract.CONTRACT_VERSION` (`1`). |
| `reportRouteStatus(status)` | Upsert one route keyed by authorized calling plugin plus `routeId`. |
| `removeRoute(routeId)` | Remove one route the plugin no longer provides. |
| `clearRoutes()` | Remove every route reported by the calling plugin. |

`PluginRouteStatusParcel` fields: `routeId` (stable, `[A-Za-z0-9._-]{1,64}`),
`label` (nonblank display name, max 64 UTF-8 bytes), `state`
(`RouteConnectionState`: `UNKNOWN=0`, `DISCONNECTED=1`, `CONNECTING=2`,
`CONNECTED=3`, `ERROR=4`), optional `statusText` (max 128 bytes), `sequence`
(monotonic per binding) and `changedAtEpochMillis`. Plugins never send their
plugin id; the host derives it from the calling UID and active binding.

Results use `RouteStatusResultCode`: `OK=0`, `INVALID_REQUEST=1`,
`UNAUTHORIZED=2`, `INACTIVE_SESSION=3`, `LIMIT_EXCEEDED=4`,
`STALE_SEQUENCE=5`, `UNKNOWN_ROUTE=6`. `UNAVAILABLE=-1` is client-only for a
missing capability, dead Binder, or transport failure and is never an
acknowledgement.

Plugins use `PluginRouteStatusReporter.fromInit(init)`; `null` means the host
does not support route status. The reporter assigns sequence/time, validates
locally, and maps transport failures to `UNAVAILABLE`. After every
(re)initialization the plugin must report all its current routes.

Host implementation obligations:

- Authorize the calling UID against the currently active plugin binding on
  every call; prefer one control instance per binding.
- Validate with `RouteStatusValidator` and store the sanitized value. Display
  unrecognized future state values as `UNKNOWN`, never as connected.
- Drop updates whose `sequence` is not newer than the stored route
  (`STALE_SEQUENCE`). Enforce `MAX_ROUTES_PER_PLUGIN` (8).
- Start each binding with no routes for that plugin, and remove its routes when
  the binding ends, the Binder dies, or the plugin is disabled. Never retain a
  stale `CONNECTED` state.
- Do not block Binder threads; hand updates to host state observers.

## License

The user's original code in this repository is licensed under the GNU General
Public License, version 3 or (at your option) any later version
(`GPL-3.0-or-later`). See [LICENSE](LICENSE) for the complete GPL version 3 text.

For Covered Work as defined in the
[additional permission](LICENSE-ADDITIONAL-PERMISSION.md), the copyright holder
grants the narrow GPL version 3, section 7 permission stated there for the
identified Google Play services components. This permission does not apply to
material for which the copyright holder lacks authority.

This declaration covers only the user's original code, not third-party
components, which retain their own licenses and copyright notices. In
particular, the Gradle wrapper launchers (`gradlew` and `gradlew.bat`) retain
their Apache License 2.0 notices. Bundled Gradle tooling and external
dependencies remain subject to their respective upstream terms. Existing
attributions and rights notices are preserved.
