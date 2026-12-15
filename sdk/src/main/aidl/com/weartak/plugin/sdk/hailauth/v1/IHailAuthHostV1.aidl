package com.weartak.plugin.sdk.hailauth.v1;

interface IHailAuthHostV1 {
    int invalidate(in byte[] nonce, long pluginGeneration);
}
