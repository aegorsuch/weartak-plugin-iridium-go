package com.weartak.plugin.sdk.point.v1;

import android.os.ParcelFileDescriptor;
import com.weartak.plugin.sdk.point.v1.IPointEndpointV1;
import com.weartak.plugin.sdk.point.v1.PointOperationV1;
import com.weartak.plugin.sdk.point.v1.PointResultV1;

/** Host-owned point control, permanently bound to the active transport connection. */
interface IPointHostV1 {
    int register(String sessionId, IPointEndpointV1 plugin);
    PointResultV1 apply(String sessionId, in PointOperationV1 operation,
        in @nullable ParcelFileDescriptor payload);
}
