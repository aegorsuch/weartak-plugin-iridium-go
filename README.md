# WearTAK Iridium GO! Plugin

## Purpose and Capabilities

Standalone WearTAK plugin for the original Iridium GO!, tracked by
[WEARTAK-434](https://issues.tak.gov/browse/WEARTAK-434).

## Status

This development build implements WearTAK plugin discovery and lifecycle,
and displays the connected Wi-Fi gateway without identifying the device.
SIP registration and Digest authentication are implemented as offline-tested
building blocks, but are not connected to the UI or live network. It does not
connect to Iridium hardware. Satellite messaging, tracking, voice, and SOS are
not implemented or validated. Do not use this project for emergency
communications.

## Point of Contacts

See [WEARTAK-434](https://issues.tak.gov/browse/WEARTAK-434).

## Ports Required

The supplied GO! was observed using UDP port 5060 for SIP. This development
build does not send network traffic.

## Equipment Required

A Wear OS watch, an original Iridium GO!, and authorized Iridium API access are
needed for integration and hardware validation.

## Equipment Supported

No device or firmware combination has been validated.

## Compilation

Use JDK 17 and Android SDK 34:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

Debug output is `app\build\outputs\apk\debug\app-debug.apk`, with package
`com.weartak.plugin.iridiumgo.dev` and the Dev host's binding permission.
To bind the Dev host, set `WEARTAK_DEBUG_KEYSTORE_FILE`,
`WEARTAK_DEBUG_STORE_PASSWORD`, `WEARTAK_DEBUG_KEY_ALIAS`, and
`WEARTAK_DEBUG_KEY_PASSWORD` to the authorized host-matching Dev key values.
The default debug key is not compatible with that host. Local release builds
are unsigned unless the WearTAK release signing environment is configured.
Satellite functionality remains unimplemented and unverified.

## Developer Notes

The canonical repository is
https://git.tak.gov/weartak-plugins/weartak-plugin-iridium-go. The GitHub
repository is a mirror.

Iridium describes its
[GO! application developer program](https://ifp.iridium.com/iridium-go-application-developer-form/)
as the route to API documentation and certification. Availability of that
documentation to this project remains unverified.

The supplied Iridium GO! 2.2.4 XAPK was inspected locally. Its base package is
`com.iridiumgo`, version code 51, minimum Android API 32; its manifest declares
a non-exported SIP service. This does not establish a supported integration
interface. The app and its code are not included in this repository.

On 2026-12-14, the original app on a phone connected to an Iridium-named Wi-Fi
network logged `Registration successful` from its SIP manager and incoming
notification XML. Logged XML element names included `signal-strength`,
`battery`, `sim-status`, and `network-registration`. These are app-log
observations, not a verified wire protocol or proof of satellite connectivity.
The phone reached its local gateway at `192.168.0.1`; do not assume every
device uses that address.

A local app-filtered capture on 2026-12-14 observed SIP `REGISTER` requests
and `200` responses to `REGISTER` and `NOTIFY` over UDP with the gateway at
`192.168.0.1:5060`. Digest authorization headers were present; their values
are not recorded here.
These observations do not establish complete authentication behavior, message
formats, or satellite connectivity. Captures can contain credentials and
message contents and must not be committed or published.

The registration building blocks generate fresh SIP transaction IDs and
Digest responses, correlate replies, and retransmit bounded UDP requests.
The caller must bind the socket to the explicitly selected Wi-Fi network and
pass the device endpoint. They have only been exercised against a local test
server, not the GO!, and do not yet refresh or unregister a live session.

The bundled WearTAK SDK is the licensed source snapshot from
https://git.tak.gov/weartak-plugins/weartak-plugin-sdk at commit
`9797b5e699e17f3f6f6a0b3c182e2ae64a1c32ca`. Its license and additional
permission are retained in `sdk\`.

TAK.gov pushes branches and tags to GitHub using a repository-scoped deploy
key, without overwriting divergent refs. CI tests each branch and merge request.
Protected `main` builds use the inherited WearTAK signing key, verify the signer
and publish a prototype APK to the GitHub mirror. The protected, masked
`GITHUB_RELEASE_TOKEN` project variable needs GitHub Contents read/write access
to the mirror. Catalog admission is not configured. Do not treat this prototype
as an operational or emergency communications device.

## License

GPL-3.0; see [LICENSE](LICENSE). The SDK's additional permission is in
[`sdk/LICENSE-ADDITIONAL-PERMISSION.md`](sdk/LICENSE-ADDITIONAL-PERMISSION.md).
