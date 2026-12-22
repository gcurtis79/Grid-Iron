# Grid Iron

![Grid Iron: soldering iron control over Bluetooth](docs/banner.png)

A free, open source Android app that monitors and controls **Bluetooth soldering irons running
[IronOS](https://github.com/Ralim/IronOS)**, with a Neon Grid look.

No account, no ads, no tracking and no internet access. See the [privacy policy](PRIVACY.md).

This was/is developed with Claude.

## Screenshots

| Control | Heat off | Settings | Connect |
|---|---|---|---|
| <img src="docs/control.png" width="200" alt="Temperature gauge with target buttons, presets, live readings and a graph"> | <img src="docs/heat-off.png" width="200" alt="Gauge showing the heat switched off while the tip is still hot"> | <img src="docs/settings.png" width="200" alt="List of soldering and sleep settings"> | <img src="docs/connect.png" width="200" alt="First screen, with buttons to find an iron or try the demo"> |

*Screenshots show the built-in demo.*

## Features

- **Live readings:** tip temperature, power, input voltage, power source, handle temperature and tip
  resistance, with a two-minute graph
- **Temperature control:** step buttons, type an exact number, or use three presets
- **Named presets:** tap to select, hold to store the current target, or hold longer to store it and give it
  a label such as "Lead-free". The phone buzzes once when it's stored and twice when it's time to let go
- **Heat off and on:** tap the gauge to cut the heat, and tap again to bring it back
- **Iron settings:** boost, sleep, power and display settings, without using the iron's menus
- **°C or °F** in the app, whichever unit the iron uses
- **Hardware and firmware** shown as your iron reports them
- **Demo mode** for trying it without an iron

## What you need

- A supported soldering iron (see below) running IronOS 2.21 or newer
- Bluetooth turned on in the iron's Advanced menu: **+** for full control, or **R** for read-only
- A phone with Android 8.0 or newer

### Supported irons

As of December 2026, the **Pinecil V2** is the only iron with Bluetooth support in IronOS, so it's the only
one that works with Grid Iron. The original Pinecil and the other irons that run IronOS don't have it.

The app isn't tied to that model. It looks for the IronOS Bluetooth service, not a product name, so future
irons should be found too if IronOS supports them in the same way. The BLE column in the
[IronOS device list](https://github.com/Ralim/IronOS#readme) shows what's supported now.

## Getting the app

Download the `.apk` file from the [latest release](../../releases/latest) on your phone and open it.
Android may ask you to allow installs from your browser. The `.aab` file is only for Google Play.

Grid Iron isn't on Google Play yet.

## Testers wanted

Have a Pinecil V2 and an Android phone? I'd love your help.

- **Try it today:** install the app from the [latest release](../../releases/latest) and tell me how it goes.
- **Join the Google Play test:** before the app can go on Google Play, at least 12 people need to stay in a
  test for 14 days in a row. It hasn't opened yet, but you can sign up now. You'll need a Google account.

To volunteer, [open an issue](../../issues/new?title=I%20want%20to%20test&body=Phone%20model%3A%0AAndroid%20version%3A%0AIron%20and%20firmware%20version%3A%0AInterested%20in%20the%20Google%20Play%20test%20(yes%2Fno)%3A)
or email [gcurtis79@gmail.com](mailto:gcurtis79@gmail.com?subject=Grid%20Iron%20tester) with your phone model,
Android version and firmware version. Issues are public, so please don't put your email address in one.

## Good to know

- **Heating starts on the iron.** IronOS has no Bluetooth command for it. The app can bring the heat back
  only while the iron is still in soldering or sleep mode.
- **"Off" lowers the target; it doesn't cut the power.** The app sets the iron's target below room
  temperature. Keep-awake pulses, if you use them, continue.
- **Changes are temporary until you tap Save to iron.** This avoids wearing out the iron's memory.
- **Some settings are left out on purpose:** the iron's own temperature unit, its calibration and its
  Bluetooth mode, because changing them remotely could be unsafe or lock the app out.

## Safety

> [!WARNING]
> A soldering iron can cause serious burns and start fires.
>
> - Never leave a powered iron unattended, and unplug it when you finish.
> - Turning the heat off in the app is **not** a power switch, and the tip stays hot for several minutes.
> - Bluetooth can drop, and readings can be late or wrong. Trust the iron's own screen and controls first.
> - Check that the iron is in its stand or in your hand before you turn the heat on or raise it.

## Disclaimer

Grid Iron is an independent community project. It does not belong to, and is not run, sponsored or endorsed
by, the makers of the iron or its firmware. Product names belong to their owners and are used only to say
what the app works with.

The app is provided "as is", without warranty of any kind. You use it at your own risk. To the extent the
law allows, the authors and contributors are not liable for injury, damage or loss arising from its use.
Sections 15 to 17 of the [licence](LICENSE) have the full terms.

## Building

You need JDK 17, Gradle 8.14 and the Android SDK (platform 36).

```sh
gradle testDebugUnitTest assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. GitHub Actions also builds each change, runs the unit
tests and walks through the demo on an emulated phone.

## Contributing

Bug reports and pull requests are welcome. For a problem with an iron, please include the hardware and firmware
shown in the top corner of the app, your Android version and your phone model. See the [roadmap](ROADMAP.md) for what's planned.

## Credits

Thanks to Ralim and the IronOS contributors for the firmware and its
[Bluetooth documentation](https://ralim.github.io/IronOS/Bluetooth), and to the authors of
[pynecil](https://github.com/tr4nt0r/pynecil), a helpful reference for how the data is decoded.

## Licence

Grid Iron is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either [version 3](LICENSE) of the License, or
(at your option) any later version.

If you publish a modified version, please give it a different name and icon so people can tell them apart.
