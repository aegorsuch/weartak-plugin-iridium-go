package com.weartak.plugin.sdk.dittodrain.v1;

/**
 * Draft, optional plugin-owned control. Its binding permission and implementation are not
 * provided here. Every call authenticates the actual host and exact live connection and lease.
 */
interface IDittoDrainV1 {
    /** Returns VERSION only for an authorized live lease, or VERSION_UNAVAILABLE. */
    int getVersion(IBinder session, long generation);

    /**
     * Atomically closes admission and returns PENDING without waiting for teardown.
     * A repeat observes the same operation without starting it twice.
     */
    int beginDrain(IBinder session, long generation, String operationId);

    /** Observes only the operation bound to this exact live lease; never waits for teardown. */
    int getDrainStatus(IBinder session, long generation, String operationId);
}
