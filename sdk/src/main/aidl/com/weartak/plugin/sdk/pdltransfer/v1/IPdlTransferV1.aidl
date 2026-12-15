package com.weartak.plugin.sdk.pdltransfer.v1;

import android.os.Bundle;

/** Optional host-owned migration control; Binder possession is not authorization. */
interface IPdlTransferV1 {
    Bundle read(String sessionId, String transferId);
    int acknowledge(String sessionId, String transferId, in byte[] nonce);
}
