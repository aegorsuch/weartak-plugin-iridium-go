package com.weartak.plugin.sdk.activation.v1;

/** Optional host-owned readiness control for the same preactivation registration. */
interface ITransportReadinessV1 {
    int promote(String sessionId);
}
