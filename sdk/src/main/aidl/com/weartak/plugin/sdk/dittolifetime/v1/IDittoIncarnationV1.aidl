package com.weartak.plugin.sdk.dittolifetime.v1;

import com.weartak.plugin.sdk.dittolifetime.v1.IDittoHostWitnessV1;

/** Optional plugin-owned broker; this interface does not itself enforce runtime isolation. */
interface IDittoIncarnationV1 {
    /** Authenticated and side-effect-free; returns VERSION or VERSION_UNAVAILABLE. */
    int getVersion();

    /** Returns PENDING when scheduled, UNCERTAIN on ambiguity, or a pre-effect rejection. */
    int prepare(IBinder session, long generation, String incarnationId, IDittoHostWitnessV1 witness);
}
