package com.weartak.plugin.sdk.ppg.v1;

import com.weartak.plugin.sdk.ppg.v1.IPpgCallbackV1;

/** Connection-bound host control. Results are PpgContractV1 result codes. */
interface IPpgHostV1 {
    int subscribe(String subscriptionId, IPpgCallbackV1 callback);
    int unsubscribe(String subscriptionId);
}
