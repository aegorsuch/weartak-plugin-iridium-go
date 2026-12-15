package com.weartak.plugin.sdk.enablepolicy.v1;

import android.os.Bundle;
import com.weartak.plugin.sdk.enablepolicy.v1.IEnablePolicyListenerV1;

/** Host-owned enable policy for the same authenticated transport binding. */
interface IEnablePolicyHostV1 {
    int register(String sessionId, IEnablePolicyListenerV1 listener);
    Bundle read(String sessionId);
    int requestEnabled(String sessionId, long expectedRevision, boolean enabled);
    int reportApplied(String sessionId, long revision, int application);
}
