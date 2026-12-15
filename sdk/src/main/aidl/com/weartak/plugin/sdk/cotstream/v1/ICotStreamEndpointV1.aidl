package com.weartak.plugin.sdk.cotstream.v1;

import android.os.ParcelFileDescriptor;
import com.weartak.plugin.sdk.cotstream.v1.CotStreamMessageV1;
import com.weartak.plugin.sdk.cotstream.v1.CotStreamResultV1;

/** Plugin-owned endpoint for a negotiated, authenticated transport session. */
interface ICotStreamEndpointV1 {
    CotStreamResultV1 send(String sessionId, in CotStreamMessageV1 message,
        in ParcelFileDescriptor payload);
}
