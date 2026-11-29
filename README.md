# ANR Lab: reading a real ANR trace to the culprit

A small Compose app that causes a real ANR on purpose, reads back the
trace the system recorded, and shows the fix.

## What breaks

- **Start sync** starts a background thread named `settings-sync`. It
  holds a `synchronized` lock in `SettingsRepository` for 15 seconds.
  `Thread.sleep` stands in for slow disk or network I/O.
- **Open settings** calls `SettingsLoader.load()` from
  `rememberCoroutineScope().launch`. In the **broken** flavor, `load()` is
  a `suspend` function that never switches dispatcher, so
  `SettingsRepository.read()` waits for the lock **on the main thread**.
- The green "Main thread heartbeat" counter stops. Send any input
  (a tap or a key press) while main is blocked. When it goes unanswered for
  5 seconds, the system raises an input-dispatch ANR and shows its own
  "isn't responding" dialog. The 5-second threshold is from
  developer.android.com/topic/performance/vitals/anr. The demo does not
  draw or fake any system UI.

## Reading the trace

After the ANR, choose **Close app** in the system dialog. Relaunch the
app and tap **Show last ANR trace**. On Android 11 (API 30) and higher,
the app calls
`ActivityManager.getHistoricalProcessExitReasons(packageName, 0, 10)`,
takes the newest record with `reason == REASON_ANR`, and reads
`ApplicationExitInfo.getTraceInputStream()`. The screen shows:

- the exit record: timestamp and the system's description
- the `"main"` thread block: the stack ends in `SettingsRepository.read`,
  waiting for a lock that another thread holds
- the `"settings-sync"` thread block: the lock holder, sleeping in
  `SettingsRepository.sync`

The full trace is saved inside the app. On the debug build, pull it with:

```
adb shell run-as dev.shipit.anrtraceanatomy.broken \
    cat files/last-anr-trace.txt > anr-trace.txt
```

Other ways to get the trace (from the ANR page on developer.android.com):

```
adb bugreport
adb root                # emulator images without Google Play only
adb shell ls /data/anr
adb pull /data/anr/<filename>
```

`getTraceInputStream()` can return null, because the system keeps traces
in a ring buffer.

## The fix

In the **fixed** flavor, `SettingsLoader.load()` wraps the read in
`withContext(Dispatchers.IO)`. The lock wait happens on an IO thread.
The heartbeat keeps counting, input is answered, and no ANR is raised.
The status changes to "Loaded … lines" when the sync releases the lock.

The ANR page on developer.android.com also suggests a further
improvement: replace primitive locks with a coroutine `Mutex`
(`Mutex.withLock`), so waiters suspend and do not block a thread.

## Build and run

```
./gradlew assembleBrokenDebug assembleFixedDebug
adb install app/build/outputs/apk/broken/debug/app-broken-debug.apk
adb install app/build/outputs/apk/fixed/debug/app-fixed-debug.apk
```

The two flavors install side by side:
`dev.shipit.anrtraceanatomy.broken` and `dev.shipit.anrtraceanatomy.fixed`.

To reproduce by hand, on the broken flavor:

1. Tap **Start sync**.
2. Tap **Open settings**. The heartbeat freezes.
3. Tap anywhere, or press a key.
4. Wait about 5 seconds. The system ANR dialog appears.
5. Tap **Close app**, relaunch, and tap **Show last ANR trace**.

minSdk is 29. The trace viewer needs API 30 or higher. compileSdk and
targetSdk are 37.
