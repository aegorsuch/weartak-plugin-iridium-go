package com.weartak.plugin.sdk.point.v1;

import android.os.ParcelFileDescriptor;
import com.weartak.plugin.sdk.point.v1.PointOperationV1;
import com.weartak.plugin.sdk.point.v1.PointResultV1;

/** Separate point endpoint; Binder possession does not authorize a call.
 * The session is bound to the authenticated connection and must be rechecked
 * before side effects. Payload readers must be bounded and cancellable.
 */
interface IPointEndpointV1 {
    PointResultV1 apply(String sessionId, in PointOperationV1 operation,
        in @nullable ParcelFileDescriptor payload);
}
