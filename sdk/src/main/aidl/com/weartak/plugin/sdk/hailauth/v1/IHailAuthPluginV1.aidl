package com.weartak.plugin.sdk.hailauth.v1;

import com.weartak.plugin.sdk.hailauth.v1.HailAuthResultV1;

interface IHailAuthPluginV1 {
    HailAuthResultV1 read(in byte[] nonce);
    HailAuthResultV1 reportCorePolicy(in byte[] nonce, long coreGeneration, int policy);
    HailAuthResultV1 ackHostDrain(in byte[] nonce, long pluginGeneration, long coreGeneration);
    HailAuthResultV1 readBarrier(in byte[] nonce, long pluginGeneration, long coreGeneration);
}
