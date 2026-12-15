package com.weartak.plugin.sdk.brokerretirement.v1;

/** Optional host-owned retirement control for a preactivation binding. */
interface IBrokerRetirementV1 {
    int retire(String sessionId);
}
