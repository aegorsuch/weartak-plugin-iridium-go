package com.weartak.plugin.sdk.dittoruntime.aidl;

import com.weartak.plugin.sdk.dittoruntime.aidl.IDittoRuntimeListenerV1;
import com.weartak.plugin.sdk.dittoruntime.model.DittoChatParcel;
import com.weartak.plugin.sdk.dittoruntime.model.DittoCotParcel;
import com.weartak.plugin.sdk.dittoruntime.model.DittoRuntimeResultParcel;
import com.weartak.plugin.sdk.ditto.v1.DittoLeaseResultV1;
import com.weartak.plugin.sdk.ditto.v1.IDittoHostControlV1;

/** Plugin-owned, host-neutral runtime and exclusive lease endpoint. */
interface IDittoRuntimeV1 {
    DittoLeaseResultV1 acquire(in IBinder session, IDittoHostControlV1 host);
    DittoLeaseResultV1 release(in IBinder session, long generation);
    /** STOPPED requires terminated workers/transports and successful native close, if instantiated. */
    DittoRuntimeResultParcel getStatus(IBinder session, long generation);
    DittoRuntimeResultParcel start(IBinder session, long generation);
    /** May return STOPPING; never report STOPPED on close failure or an uncertain outcome. */
    DittoRuntimeResultParcel stop(IBinder session, long generation);
    DittoRuntimeResultParcel publishCot(IBinder session, long generation, in DittoCotParcel cot);
    DittoRuntimeResultParcel sendChat(IBinder session, long generation, in DittoChatParcel chat);
    DittoRuntimeResultParcel registerListener(IBinder session, long generation, IDittoRuntimeListenerV1 listener);
    DittoRuntimeResultParcel unregisterListener(IBinder session, long generation, IDittoRuntimeListenerV1 listener);
}
