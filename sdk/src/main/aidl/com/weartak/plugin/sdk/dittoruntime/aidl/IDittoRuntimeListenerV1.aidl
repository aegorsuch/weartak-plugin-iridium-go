package com.weartak.plugin.sdk.dittoruntime.aidl;

import com.weartak.plugin.sdk.dittoruntime.model.DittoChatParcel;
import com.weartak.plugin.sdk.dittoruntime.model.DittoCotParcel;
import com.weartak.plugin.sdk.dittoruntime.model.DittoRuntimeStatusParcel;

/** Callbacks may arrive after unregister or lease invalidation; recipients check the lease. */
oneway interface IDittoRuntimeListenerV1 {
    void onStatus(IBinder session, long generation, in DittoRuntimeStatusParcel status);
    void onCot(IBinder session, long generation, in DittoCotParcel cot);
    void onChat(IBinder session, long generation, in DittoChatParcel chat);
}
