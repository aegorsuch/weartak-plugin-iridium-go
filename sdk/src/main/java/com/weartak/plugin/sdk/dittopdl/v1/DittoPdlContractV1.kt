package com.weartak.plugin.sdk.dittopdl.v1

import com.weartak.plugin.sdk.community.v1.CommunityIdentityContract
import com.weartak.plugin.sdk.pdltransfer.v1.PdlTransferContractV1

/**
 * Optional plugin-owned custom PDL provisioning wire. The SDK supplies no service,
 * permission, authentication, persistence, runtime transitions, or recovery.
 */
object DittoPdlContractV1 {
    const val VERSION = 1
    const val VERSION_UNAVAILABLE = 0
    const val STATUS_EXTRA_VERSION = "com.weartak.plugin.ditto.pdl.control.version"

    const val PLUGIN_PACKAGE = "com.weartak.plugin.ditto"
    const val SERVICE = "com.weartak.plugin.ditto.pdl.DittoPdlServiceV1"
    const val ACTION = "com.weartak.plugin.ditto.action.PDL_V1"
    const val BIND_PERMISSION = "com.weartak.plugin.ditto.permission.BIND_DITTO_PDL_V1"

    const val MAX_OPERATION_ID_UTF8_BYTES = PdlTransferContractV1.MAX_TRANSFER_ID_BYTES
    const val MAX_IDENTITY_UTF16_UNITS = CommunityIdentityContract.MAX_IDENTITY_LENGTH

    /** Shape checks do not establish randomness or uniqueness. */
    fun isValidOperationId(value: String?): Boolean = PdlTransferContractV1.isValidTransferId(value)

    /** Shape checks do not establish identity format, license, or startup eligibility. */
    fun isValidIdentitySize(value: String?): Boolean =
        value != null && value.isNotEmpty() && value.length <= MAX_IDENTITY_UTF16_UNITS
}

object DittoPdlSessionResultV1 {
    const val OK = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val BUSY = 4
    const val UNAVAILABLE = 5
    const val UNCERTAIN = 6
}

object DittoPdlApplyResultV1 {
    const val ACCEPTED_PENDING = 0
    const val INVALID_ARGUMENT = 1
    const val UNAUTHORIZED = 2
    const val INACTIVE_SESSION = 3
    const val BUSY = 4
    const val UNAVAILABLE = 5
    const val UNCERTAIN = 6
    const val OPERATION_CONFLICT = 7
}

object DittoPdlStatusV1 {
    const val UNKNOWN = 0
    const val PENDING = 1
    const val APPLIED = 2
    const val SAVED_PENDING_ACTIVATION = 3
    const val FAILED_SAVED = 4
    const val REJECTED = 5
    const val UNAUTHORIZED = 6
    const val INACTIVE_SESSION = 7
    const val UNCERTAIN = 8
}
