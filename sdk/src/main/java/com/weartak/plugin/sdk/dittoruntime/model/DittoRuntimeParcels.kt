package com.weartak.plugin.sdk.dittoruntime.model

import android.os.Parcelable
import kotlinx.parcelize.Parcelize

/** OK carries status; failures carry no status or free-form diagnostic data. */
@Parcelize
data class DittoRuntimeResultParcel(
    val code: Int,
    val status: DittoRuntimeStatusParcel? = null,
) : Parcelable

@Parcelize
data class DittoRuntimeStatusParcel(
    val state: Int,
) : Parcelable

/** Complete CoT XML event, including track events; the size limit uses UTF-8 bytes. */
@Parcelize
data class DittoCotParcel(
    val xml: String,
) : Parcelable

/** Conversation and message identifiers are opaque application data, not credentials. */
@Parcelize
data class DittoChatParcel(
    val conversationId: String,
    val messageId: String,
    val text: String,
    val sentAtEpochMillis: Long,
) : Parcelable
