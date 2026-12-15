package com.weartak.plugin.sdk.dittopdl.v1;

import android.os.IBinder;

/** Optional plugin-owned, authenticated custom PDL provisioning control. */
interface IDittoPdlControlV1 {
    int openSession(in IBinder session);
    int closeSession(in IBinder session);
    int getVersion(in IBinder session);
    int applyCustomPdl(in IBinder session, String operationId, String encodedIdentity);
    int getApplyStatus(in IBinder session, String operationId);
}
