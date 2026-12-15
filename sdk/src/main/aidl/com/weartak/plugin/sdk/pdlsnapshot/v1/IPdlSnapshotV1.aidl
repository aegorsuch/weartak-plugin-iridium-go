package com.weartak.plugin.sdk.pdlsnapshot.v1;

import android.os.Bundle;

/** Dedicated, authenticated one-time settings migration control. */
interface IPdlSnapshotV1 {
    Bundle read(String sessionId, String transferId);
    int acknowledge(String sessionId, String transferId, in byte[] nonce);
}
