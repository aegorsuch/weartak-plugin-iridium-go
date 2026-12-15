package com.weartak.plugin.sdk.pointcutover.v1;

import android.os.Bundle;

/** Optional host-owned paired point migration control. */
interface IPointCutoverV1 {
    Bundle read(String sessionId, String transferId);
    int acknowledge(String sessionId, String transferId, in byte[] nonce);
}
