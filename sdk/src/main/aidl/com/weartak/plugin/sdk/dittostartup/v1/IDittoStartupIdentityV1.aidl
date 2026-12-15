package com.weartak.plugin.sdk.dittostartup.v1;

import android.os.Bundle;

/**
 * Optional host-owned, lease-bound startup identity control.
 * The descriptor is version-specific; Binder possession is not authorization.
 * Implementations must enforce DittoStartupIdentityContractV1 before enabling it.
 */
interface IDittoStartupIdentityV1 {
    /** Registers one bounded read before loading data; success includes a completion nonce. */
    Bundle readStartup(IBinder session, long generation, long readId);
    /** Acknowledges a received response after its handoff or discard is complete. */
    int finishRead(IBinder session, long generation, long readId, in byte[] nonce, int disposition);
    /** Closes read admission without waiting for outstanding reads. */
    int beginDrain(IBinder session, long generation);
    /** Succeeds only when draining and every issued response is acknowledged. */
    int finalizeRevoke(IBinder session, long generation);
}
