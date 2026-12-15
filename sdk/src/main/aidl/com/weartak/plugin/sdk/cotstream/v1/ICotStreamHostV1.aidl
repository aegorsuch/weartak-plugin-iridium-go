package com.weartak.plugin.sdk.cotstream.v1;

import android.os.ParcelFileDescriptor;
import com.weartak.plugin.sdk.cotstream.v1.ICotStreamEndpointV1;
import com.weartak.plugin.sdk.cotstream.v1.CotStreamMessageV1;
import com.weartak.plugin.sdk.cotstream.v1.CotStreamResultV1;

/** Host-owned control for a negotiated, authenticated transport session. */
interface ICotStreamHostV1 {
    int register(String sessionId, ICotStreamEndpointV1 endpoint);
    CotStreamResultV1 send(String sessionId, in CotStreamMessageV1 message,
        in ParcelFileDescriptor payload);
}
