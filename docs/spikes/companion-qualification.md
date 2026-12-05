# Phase 6 companion qualification

## Automated preview checks

The companion smoke run uses a Play debug fixture on the Android 16 emulator. It runs an immediate reminder through WorkManager, persists a future reminder, force-stops and relaunches Agnoton, and uses the real companion panel Stop action. Instrumentation then checks the restored queue, sends the actual notification Stop PendingIntent, and drives the volume chord through MainActivity. Android’s Assist action must open the companion. The test checks the presence of the notification’s Review approval action. The earlier research smoke checks the existing approval dialog and cancellation.

## Physical tests

Run the same checklist on the OPPO CPH2495 with Android 15 and a second OEM device such as Samsung Galaxy. Record model, Android release, OEM build, Agnoton version and power settings for each result.

1. In **Settings → Companion**, allow notifications. Open the battery-settings link. On OPPO, look up **App battery management** and check that Agnoton’s background activity can be allowed. On Samsung, open **Background usage limits** and check the **Never auto sleeping apps** list. Record the exact route your firmware presents and whether the system link got you there.
2. Schedule a reminder near the end of an eight-hour idle period. Unplug, lock the screen and leave Agnoton idle. Record original due time, wake time, actual notification time and whether the task result and companion preference reappear after unlocking. Repeat with the app process killed using an authorized test driver. Android WorkManager provides flexible scheduling. An explicit Android force-stop suspends app work until the app is relaunched.
3. Start a task and check that the notification text excludes the request and any private approval detail. Repeat Stop all through the panel, the notification and the two volume keys while Agnoton is focused. Verify pending tasks are cancelled and an interrupted approve dialog cannot commit.
4. Confirm the companion is absent on the lock screen, other apps and during calls. Check TalkBack navigation and the assistant gesture after selecting Agnoton in Android’s assistant role chooser.
5. Repeat the companion launch and queue checks on both editions. Complete the separate Phase 5 physical isolation test before qualifying live background device peek or control.
