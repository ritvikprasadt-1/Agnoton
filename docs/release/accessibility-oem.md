# Accessibility and OEM verification

## Source review

Builder and Today use Material controls with visible labels. The text fields identify their purpose and the controls expose disabled state while work is unavailable. The study answer stays hidden until its reveal control is activated. The Android text-selection entry requests a read-only copy. Notification, tile and widget labels identify Agnoton. Offline narration uses the system's installed on-device voice when one is available.

Open checks include TalkBack order in the horizontally scrolling Today tabs, keyboard focus after changing Builder files, the web preview at 200% text size, notification actions under TalkBack, and widget contrast on a light launcher. Test these on real devices before release.

## Device matrix

| Device | Android | Coverage to collect | Status |
| --- | --- | --- | --- |
| Android Studio x86_64 emulator | 16 | CI airplane-mode, Builder preview, saved explainer and startup diagnostics | CI evidence |
| OPPO CPH2495 | 15 | Offline speech and Termux, TalkBack, ColorOS battery controls, eight-hour idle, shape and WebView rendering, model resource use | Hardware evidence pending |
| Samsung Galaxy, model to be recorded | Record exact release | One UI battery controls, eight-hour idle, OTA continuity, widget, tile, TalkBack and PDF text extraction | Hardware evidence pending |
| Minimum API test device | 26 | App install, local deterministic commands, Builder, graceful speech and PDF capability gates | Hardware evidence pending |

For every physical run, record the app SHA, build fingerprint, time zone, battery settings and permission grants. Test compact portrait, landscape, 200% font size, Reduce Motion and an offline restart. [Offline demo](../spikes/offline-beta.md) · [Battery and companion checklist](../spikes/companion-qualification.md)
