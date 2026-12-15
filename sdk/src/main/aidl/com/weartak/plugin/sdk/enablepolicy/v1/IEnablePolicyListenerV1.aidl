package com.weartak.plugin.sdk.enablepolicy.v1;

/** Unreliable change hint; read the authoritative state before acting. */
oneway interface IEnablePolicyListenerV1 {
    void onPolicyChanged(String sessionId, long revision);
}
