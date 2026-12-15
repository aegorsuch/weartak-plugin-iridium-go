package com.weartak.plugin.sdk.ppg.v1;

import com.weartak.plugin.sdk.ppg.v1.PpgBatchV1;
import com.weartak.plugin.sdk.ppg.v1.PpgStateV1;

/** Plugin callback; host dispatches state and batches in stream order. */
interface IPpgCallbackV1 {
    void onState(in PpgStateV1 state);
    void onSamples(in PpgBatchV1 batch);
}
