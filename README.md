# Shelly Garage Auto

A one-button Android Auto app that opens a garage door through a
[Shelly](https://www.shelly.com/) relay, using the Shelly Cloud API.

No unlocking the phone, no waiting for the Shelly app to load: tap **Open garage**
on the car screen when you get home.

- Car UI: [Android for Cars App Library](https://developer.android.com/training/cars/apps), IoT category
- Shelly call: `POST {server}/device/relay/control` (`turn=on`) via the free Cloud Control API
- Phone UI: a settings screen to enter your server URL, auth key and device ID
- English and Hungarian UI

## 1. Prepare the Shelly

Garage door openers expect a short button press, not a switch that stays on.
In the Shelly app, set an **auto-off timer** on the relay (for example 1 second).
The app only sends "on"; the Shelly switches itself off.

Then collect:

| Value | Where to find it |
|---|---|
| Server URL | control.shelly.cloud → profile picture → Edit profile info → Home Settings → Cloud Key (e.g. `https://shelly-42-eu.shelly.cloud`) |
| Auth key | Same place |
| Device ID | Device → Settings → Device information |
| Channel | Relay number, usually `0` |

The auth key gives full control over every device in your Shelly account.
It is stored only in the app's private storage on your phone (backups are disabled).
Never commit it anywhere.

## 2. Build and install

You need [Android Studio](https://developer.android.com/studio). It ships with the JDK and Android SDK.

1. **File → Open**, and pick this folder. Let Gradle sync.
2. Connect your phone with USB debugging on, then press **Run**.
   For a standalone APK, use **Build → Generate App Bundles or APKs → Build APK(s)**.
3. Open **Garage** on the phone and tap **Settings** and enter the values from step 1. **Save**.
   **Open garage** on the home screen sends a real command, so the garage will open.

GitHub Actions also builds an APK on every push (**Actions → Build APK → Artifacts**).

## 3. Let Android Auto show the app

Android Auto only lists Play Store apps by default. To show a sideloaded app:

1. On the phone, open Android Auto settings and tap **Version** about 10 times to unlock developer mode.
2. Use the ⋮ menu to open **Developer settings**, then turn on **Unknown sources**.
3. Connect to the car. **Garage** appears in the app launcher.

## Arrival question (optional)

The phone can ask **"Nyissam a garázst?"** (Hungarian for "Shall I open the garage?") when you get home:

1. A chosen car connects over Bluetooth, and the app starts watching the GPS position.
2. You enter the zone after being outside it. Leaving home never triggers the question.
3. The phone asks aloud and listens. It opens on "igen" or the **Open** button, and on nothing else.

Set it up on the phone under **Arrival question**. **Test mode** is on by default and sends nothing.
The app sends one command per approach and never resends it, because a second pulse could stop or close the gate.
The gate position is stored only on the phone.

The relay works like a push button, so on an open door it would close it. If a light on another Shelly
is switched by a door sensor (on while the garage is open), enter its device ID in the settings.
The app then checks it first: it sends nothing when the garage is open, and a spoken yes counts
only when the garage is surely closed. Without this, only the button opens.

The question also appears on the lock screen, so anyone holding the phone in a connected car
in the zone can answer it.

## Testing without a car

1. Install the **Android Auto Desktop Head Unit Emulator** from the SDK Manager (SDK Tools tab).
2. In Android Auto developer settings, choose **Start head unit server**.
3. Run:
   ```bash
   adb forward tcp:5277 tcp:5277
   $ANDROID_HOME/extras/google/auto/desktop-head-unit
   ```

## Security notes

- Debug builds accept any Android Auto host, which the DHU needs.
  Release builds accept only Google's known Android Auto / Automotive hosts, so other apps on the phone can't bind to the service and trigger the garage.
- CI signs the release with the key in the `KEYSTORE_BASE64` and `KEYSTORE_PASSWORD` secrets. Local builds use the debug key.

## Project layout

```
app/src/main/java/io/github/enolikingdev/shellygarage/
├── MainActivity.kt            # phone home screen with the open button
├── SettingsActivity.kt        # Shelly Cloud details
├── arrival/                   # zone, car Bluetooth, spoken question
├── car/
│   ├── GarageCarAppService.kt # Android Auto entry point
│   └── GarageScreen.kt        # the single-button car screen
└── shelly/
    ├── ShellyCloudClient.kt   # Cloud API call
    ├── ShellyConfig.kt
    └── SettingsStore.kt
```

## License

MIT, see [LICENSE](LICENSE).
