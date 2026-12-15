package com.weartak.plugin.sdk.dittolifetime.v1;

/** Host-owned witness bound to one authenticated connection and ownership lease. */
interface IDittoHostWitnessV1 {
    /** Called directly by the worker; GRANTED only after durable grant and death link. */
    int register(IBinder session, long generation, String incarnationId, IBinder lifetime);

    /** Rechecks the exact registered tuple; GRANTED is not a revocation barrier. */
    int getGrantStatus(IBinder session, long generation, String incarnationId, IBinder lifetime);
}
