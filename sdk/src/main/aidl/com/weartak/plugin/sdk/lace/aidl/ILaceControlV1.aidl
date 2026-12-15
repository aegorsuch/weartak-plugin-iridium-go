package com.weartak.plugin.sdk.lace.aidl;

import com.weartak.plugin.sdk.lace.model.LaceReportParcel;
import com.weartak.plugin.sdk.lace.model.LaceResultParcel;

interface ILaceControlV1 {
    LaceResultParcel read();
    LaceResultParcel save(long expectedRevision, String mutationId, in LaceReportParcel report);
    LaceResultParcel reset(long expectedRevision, String mutationId);
    LaceResultParcel setActive(long expectedRevision, String mutationId, boolean active);
}
