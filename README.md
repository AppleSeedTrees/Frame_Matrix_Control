# Frame Matrix Control

A desktop app for the [Framework Laptop 16](https://frame.work/laptop16) LED Matrix input modules. It shows PC readings, a countdown timer, animations and Old School RuneScape stats on the left and right modules, and lets other apps on the same computer draw on them.

![The Display tab, with memory in the clouds bar on the left and the helix animation on the right](docs/display-tab.png) ![The Timer tab, with the falling sand countdown](docs/timer-tab.png)

## What it can show

- **PC readings:** CPU, memory, CPU temperature, fan speed, network, disk, battery, Wi-Fi, CPU clock, every CPU core as a heatmap, and both of the Framework 16's GPUs, with the dGPU on top and the iGPU below on one module, so you can see which one a game is using.
- **Fourteen styles** for each reading: flames, a 90s car dashboard, rain, a waterfall of the last 34 seconds, and bars filled with a helix, clouds, stripes, plasma, waves, soda fizz, lightning, an equalizer, stars or a climbing vine. Add a small icon on top, or a line at the last 30 seconds' peak.
- **Auto mode** rotates through the readings, or shows whatever is unusual right now, such as a hot GPU or a nearly full disk.
- **A countdown timer** with its own tab. Eight countdown bars drain or crumble to zero, then a calm ending plays (ripples, tide, clouds, a UFO beam and more). It can also be started from a terminal or a keyboard shortcut with `--timer 25m`.
- **20 animations**, also for the lock screen, and an **animation maker** to draw your own frame by frame.
- **Old School RuneScape** through RuneLite and the ESP32 XP Tracker plugin: Hitpoints, Prayer, XP to the next level, XP drops with the skill's symbol, and a pulsing edge when Hitpoints or Prayer is low.
- **Brightness and contrast** sliders, dimming in a dark room with the built-in light sensor, and a battery saver.
- **A local API** on `127.0.0.1:18765` so other apps can send frames. See [PROTOCOL.md](PROTOCOL.md).

Every option is described in [docs/FEATURES.md](docs/FEATURES.md).

## Install

Download the file for your system from the [Releases page](https://github.com/AppleSeedTrees/Frame_Matrix_Control/releases). The app finds the modules by itself, works out which is left and which is right, and keeps running when you close its window. Open it again to bring the window back, or press **Quit** to stop it.

### Windows

1. Download `frame-matrix-control-<version>-windows.msi` and open it. Java is included, so nothing else is needed.
2. The installer isn't signed, so Windows SmartScreen may say "Windows protected your PC". Click **More info**, then **Run anyway**.
3. Open **Frame Matrix Control** from the Start menu.

To start it when you log in, press Win+R, type `shell:startup`, and put a shortcut to Frame Matrix Control in the folder that opens.

### Debian, Ubuntu and Fedora

Download the `.deb` (Debian, Ubuntu, Pop!_OS, Linux Mint) or the `.rpm` (Fedora, openSUSE). Java is included.

```sh
sudo apt install ./frame-matrix-control_<version>_amd64.deb    # or: sudo dnf install ./frame-matrix-control-<version>-1.x86_64.rpm
sudo cp /opt/frame-matrix-control/lib/dist/70-frame-matrix-control.rules /etc/udev/rules.d/
sudo udevadm control --reload && sudo udevadm trigger
```

The udev rule lets the app open the modules without joining the `dialout` or `uucp` group. Then open **Frame Matrix Control** from your app menu, or run `/opt/frame-matrix-control/bin/frame-matrix-control`. To start it at login, add it to your desktop's autostart (in KDE: System Settings, Autostart).

### Arch, CachyOS and other Arch-based systems

Install `frame-matrix-control-bin` from the AUR, for example with `yay -S frame-matrix-control-bin`. It installs the udev rule, a menu entry and the `frame-matrix-control` command, and needs Java 21 or newer (`jre21-openjdk`). To start it at login:

```sh
systemctl --user enable --now frame-matrix-control
```

The package's files are in [packaging/aur](packaging/aur).

### Any Linux, with the jar

You need Java 21 or newer. Download `frame-matrix-control-<version>-all.jar` from the release and the udev rule from [dist/](dist/), then:

```sh
sudo cp 70-frame-matrix-control.rules /etc/udev/rules.d/
sudo udevadm control --reload && sudo udevadm trigger
java -jar frame-matrix-control-<version>-all.jar
```

[dist/frame-matrix-control.service](dist/frame-matrix-control.service) is a systemd user service that starts the jar at login; the steps are at the top of the file.

## What works where

The app is developed on a Framework 16 with CachyOS and KDE Plasma, and everything works there. Other systems are less tested:

| Feature | Linux | Windows |
| --- | --- | --- |
| Modules, preview, timer, animations, RuneLite, local API | Yes | Yes, not yet tried on a real laptop |
| CPU, memory, CPU temperature, fan, network | Yes | Yes, not yet tried on a real laptop |
| Battery, disk, Wi-Fi, CPU clock, CPU cores heatmap | Yes | No |
| dGPU and iGPU load | AMD graphics only, which is what the Framework 16 has | Yes, not yet tried on a real laptop |
| dGPU memory, temperature and power | AMD graphics only | No |
| Power profile shown in the window | KDE Plasma only | No |
| Lock screen animation | Tested on KDE Plasma; other desktops that report the lock to logind or the screen saver should work | Yes, not yet tried on a real laptop |
| Dimming with the room's light | Yes | Yes, not yet tried on a real laptop |

If something doesn't work on your system, please [open an issue](https://github.com/AppleSeedTrees/Frame_Matrix_Control/issues) and include what `--sensors` prints.

## Command line

Run `frame-matrix-control` (AUR), `/opt/frame-matrix-control/bin/frame-matrix-control` (.deb or .rpm) or `java -jar frame-matrix-control-<version>-all.jar` with one of these:

```sh
frame-matrix-control              # open the window
frame-matrix-control --background # run without the window
frame-matrix-control --list       # list the modules found
frame-matrix-control --sensors    # print the PC readings for 5 seconds
frame-matrix-control --timer 25m  # start a 25 minute timer in the running app
frame-matrix-control --timer stop # stop it, or dismiss its ending
```

## Build it yourself

You need Java 21. `./gradlew fatJar` builds `build/libs/frame-matrix-control-<version>-all.jar`, and `./gradlew test` runs the tests. The version is set in [gradle.properties](gradle.properties).

## Make a release

Releases are built by GitHub Actions ([.github/workflows/release.yml](.github/workflows/release.yml)):

1. On GitHub, open **Releases**, then **Draft a new release**.
2. Under **Choose a tag**, type a new tag such as `v0.9.0` and pick **Create new tag on publish**. Leave the target as `main`.
3. Press **Generate release notes** if you like, then **Publish release**.

When the build on the **Actions** tab finishes, the Windows installer, the `.deb`, the `.rpm`, the jar and a `SHA256SUMS` file appear on the release. The version number comes from the tag. For the AUR, update `pkgver` in [packaging/aur/PKGBUILD](packaging/aur/PKGBUILD) and follow [packaging/aur/README.md](packaging/aur/README.md).

## License

[MIT](LICENSE)
