package com.weartak.plugin.sdk.cutover.v1;

import android.os.Bundle;

/** Optional host-owned migration completion and reconciliation control. */
interface ICutoverCompletionV1 {
    Bundle readCutover(String sessionId);
    int commitCutover(String sessionId, String cutoverId);
}
