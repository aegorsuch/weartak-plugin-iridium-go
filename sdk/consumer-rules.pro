# Keep AIDL stubs and contract parcelables for release consumers (host/plugins).
-keep class com.weartak.plugin.sdk.aidl.** { *; }
-keep class com.weartak.plugin.sdk.lifecycle.** { *; }
-keep class com.weartak.plugin.sdk.binder.** { *; }
-keep class com.weartak.plugin.sdk.model.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class com.weartak.plugin.sdk.mopp.aidl.** { *; }
-keep class com.weartak.plugin.sdk.mopp.model.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class com.weartak.plugin.sdk.lace.aidl.** { *; }
-keep class com.weartak.plugin.sdk.lace.model.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class com.weartak.plugin.sdk.routestatus.aidl.** { *; }
-keep class com.weartak.plugin.sdk.routestatus.model.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class com.weartak.plugin.sdk.dittoruntime.aidl.** { *; }
-keep class com.weartak.plugin.sdk.dittoruntime.model.** implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keep class com.weartak.plugin.sdk.ditto.v1.** { *; }
-keep class com.weartak.plugin.sdk.community.v1.** { *; }
-keep class com.weartak.plugin.sdk.dittostartup.v1.** { *; }
-keep class com.weartak.plugin.sdk.dittopdl.v1.** { *; }
-keep class com.weartak.plugin.sdk.dittodrain.v1.** { *; }
-keep class com.weartak.plugin.sdk.dittolifetime.v1.** { *; }
-keep class com.weartak.plugin.sdk.point.v1.** { *; }
-keep class com.weartak.plugin.sdk.pdltransfer.v1.** { *; }
-keep class com.weartak.plugin.sdk.activation.v1.** { *; }
-keep class com.weartak.plugin.sdk.pointcutover.v1.** { *; }
-keep class com.weartak.plugin.sdk.cotstream.v1.** { *; }
-keep class com.weartak.plugin.sdk.cutover.v1.** { *; }
-keep class com.weartak.plugin.sdk.pdlsnapshot.v1.** { *; }
-keep class com.weartak.plugin.sdk.enablepolicy.v1.** { *; }
-keep class com.weartak.plugin.sdk.brokerretirement.v1.** { *; }
-keep class com.weartak.plugin.sdk.ppg.v1.** { *; }
-keep class com.weartak.plugin.sdk.hailauth.v1.** { *; }
