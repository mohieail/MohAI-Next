# Privacy and permissions

## Camera Moments

The Moments feature will be opened by the user from inside MohAI. Camera permission is requested only when the user enters the camera experience. A clear in-app indicator and close control remain visible while the camera is active.

The first implementation target is a live camera preview with on-device face detection and a 3D companion anchor positioned beside the detected face/body region when supported. Face detection is used to position and animate the companion; it is not identity recognition. No face template or biometric identity is stored.

Saving a photo is a separate user action. The original photo remains unchanged unless the user explicitly chooses to export a composited copy. No image is uploaded by default.

Depth-aware placement, realistic shadows, occlusion, and convincing touch interactions depend on ARCore/device depth support and model quality. Devices without those capabilities receive a simpler 2D/3D overlay rather than a false promise of full realism.

## Microphone and wake phrase

Wake-phrase listening is opt-in. Android requires microphone permission and a visible foreground-service notification for sustained microphone access. MohAI must show a clear listening state and a one-tap stop control. Listening must stop when the user disables it; force-stop, permission revocation, or OS restrictions may also stop it.

The wake phrase is initially "MOHAI". Audio should be processed on-device where practical and must not be uploaded or retained by default.

## Floating companion

The floating companion uses Android's special "display over other apps" permission. The app must explain why it needs this permission and open the relevant Android settings page only after the user chooses to enable the floating companion. The companion can be dragged, hidden from the app's own control, and dismissed through Android controls.

## Data retention

No camera frames, microphone buffers, or face-derived data are persisted unless the user explicitly requests a saved output. Private content must not be written to diagnostic logs.
