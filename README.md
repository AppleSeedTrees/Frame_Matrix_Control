# Frame Matrix Control

An open-source desktop app for the Framework Laptop 16 LED Matrix modules. It shows PC stats, fan speeds and more on the left and right modules, and lets other local apps, such as a RuneLite plugin, draw on them through a paired local API.

**Status:** early work. The app has a window with a live preview, PC readings (CPU, memory, temperature, fan speed, network, both GPUs), an ocean countdown timer, clocks and dates, and the connection for apps such as the RuneLite plugin. The paired API comes next.

![The Frame Matrix Control window](docs/window.png) ![CPU flames and memory dashboard](docs/cpu-memory.png)

## What it does today

- A window with a live preview of both modules. Pick what each side shows in up to three labelled menus: the **Group** (**System monitoring**, **OSRS**, **Animations**, **Time and weather** or **Other**), what it **Shows** in that group (a PC reading, a RuneLite reading or the images the RuneLite plugin sends, one of 20 animations, a clock, a date, the weather, or off), and its **Look**. The Look menu for a reading is grouped under Classic, Animated bars, Drawn bars and Still bars, and the clock's under Digits, Faces and Nature. Under the modules are the tabs: **Display**, **Time and weather**, **OSRS**, **Animations**, and **Timer and alarm**.
- **Clocks and dates** (under **Time and weather**). Each side picks its own, so one module can show the time and the other the date.
  - **Clock** styles: **Small digits**; **Big digits** (hours over minutes, a blinking colon and a seconds line); **Flip clock** (big digits that roll down when they change); **Binary** (a column of dots per digit); **Bar clock** (bars that rise through the day, the hour and the minute); **Dial** (a small face with hands, digits below); **Pendulum** (one swing a second under the time); **Water clock** (water rises through the hour, a drop each second); **Hourglass** (sand drains through the hour); **Sun and moon** (a sun arcs across the day, a moon and stars at night); **Dot grid** (a pip per hour, a dot per minute, a spark round the edge); and **Sunrise and sunset** (the sun rises over a horizon, sets, and the moon rises after).
  - The two sun clocks use the real sunrise and sunset for where you are, worked out on the laptop with no internet. Set where you are on the **Time and weather** tab: search for your town, type the latitude and longitude, or press **Pick on a map…** and click the spot. Until you do, the app guesses from your time zone.
  - **Date** styles: **Day over month**; **Weekday words** (SU, 20, DE, 26); **Calendar page** (a dot per day, today blinking); **Month bar** (fills through the month, a tick each Monday); and **Year of months** (a line per month, filled up to today).
- **Weather** (under **Time and weather**), from [Open-Meteo](https://open-meteo.com/). Five styles: **Temperature** (an icon, the temperature, today's high and low); **Live sky** (the weather itself, moving: sun rays, a moon and stars at night, clouds, fog, rain or snow at the real rate, lightning in a storm); **Next 12 hours** (a bar per hour for the temperature, a dot when rain is likely); **Rain next 2 hours** (minutes until rain, then how much is due in each 15 minutes); and **Week ahead** (a line per day from low to high, with a dot for rain, snow or sun). Pick °C or °F on the **Time and weather** tab.
  - Set your location on the **Time and weather** tab, by searching for your town or typing the latitude and longitude. A town search sends only the name you typed to Open-Meteo's place search, and only when you press Search. No forecast is asked for until a location is set and a module shows the weather or a sun clock. Then the app asks Open-Meteo for the forecast every 15 minutes, with your place rounded to about a kilometre; Open-Meteo says its server logs can hold the coordinates and are deleted after 90 days. Open-Meteo is free for non-commercial use with no key.
  - When a forecast is there, the two sun clocks use Open-Meteo's sunrise and sunset; offline, they work them out on the laptop.
  - **Pick on a map…** opens a map with a pin at your location. Click anywhere to move the pin there (to about 10 m), drag to move the map, and scroll or use **+** and **−** to zoom; the arrow keys and Enter work too. The town search and the latitude and longitude boxes follow the pin, and the pin follows them. The map is [OpenStreetMap](https://www.openstreetmap.org/copyright) (© OpenStreetMap contributors), used as its [tile policy](https://operations.osmfoundation.org/policies/tiles/) asks: nothing is fetched until the map window opens, then only the tiles in view, with the app named in each request. OpenStreetMap sees the area you look at. Tiles are kept in your cache folder (`~/.cache/frame-matrix-control/map-tiles` on Linux, `%LOCALAPPDATA%\frame-matrix-control\map-tiles` on Windows) for as long as the server says, a week when it says nothing. To use another tile server, set `map.tiles` in the settings file to its https address with `{z}`, `{x}` and `{y}`.
  - Weather data by [Open-Meteo.com](https://open-meteo.com/) ([CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).
- PC readings: CPU usage, memory usage, CPU temperature (from this computer's idle temperature up to 100 °C), fan speed (against the fastest seen, at least 4000 RPM; the number is in hundreds of RPM), and network traffic (auto-scaled like Windows Task Manager to the busiest moment of the last minute; the number is the % of that scale). Only adapters with real hardware behind them count, so Docker and VM bridges don't count the same traffic twice. The window shows the exact reading under each side.
- More readings, from plain files Linux keeps under `/sys` and `/proc` (none need root):
  - **Battery charge** and **Battery power** (watts going in or out). On the Display tab, **Battery saver** can dim the modules to half or turn them off once the charger is unplugged and the charge is that low. A timer you started still shows.
  - **Network: download** and **Network: upload**, each scaled like the network reading, and **Wi-Fi signal** (link quality, with the dBm in the window).
  - **Disk activity** (read plus write on the physical disks, scaled to the busiest moment of the last minute), **Disk: read** and **Disk: write** on their own, and **Disk space used** on the disk your home folder is on. On Btrfs the free space is the kernel's estimate, which is close on a single-disk laptop.
  - **CPU clock speed**: the average of all cores against the fastest the CPU can go; the dashboard shows hundreds of MHz. The window also shows the fastest core and the power profile from KDE's battery menu (power save, balanced or performance).
- **GPU: dGPU memory**, **dGPU temperature** (with the hotspot in the window) and **dGPU power (watts)**, read only while the dGPU is awake, so they never wake it.
- GPU readings for the Framework 16's two graphics chips: the **dGPU** (the Radeon RX 7700S graphics module) and the **iGPU** (the Radeon 780M in the processor, which drives the screen). Show either one in any style, or pick **GPU: dGPU over iGPU** to see both on one module: the dGPU in the top half and the iGPU in the bottom half, each drawn in the side's style (any of the bar styles below), with a tiny D at the top and I at the bottom, so it is easy to see which one a game is using. When Linux has powered the dGPU down to save battery, its half goes dark with a dotted line, and the app never wakes it to read it: it checks the card's power state first and reads nothing else while it sleeps, and leaves an idle card alone long enough for it to go back to sleep. The readings come from the amdgpu driver in `/sys/class/drm`, so they are Linux only. `--sensors` lists which card is which.
- An **ocean countdown timer**. Set the minutes in the window (or pick 5, 15 or 25 min) and press Start. The timer has its own tab in the window, and the tab shows the time left while it runs. While it runs it takes over both modules: the left one is a bar that drains from the top to the bottom, and the right one shows the minutes over the seconds (or untick **Time left on the right module** to have both drain together). **Countdown** picks the bar: **Ocean water** (a rippling surface), **Clouds**, **Starfield**, **Helix**, **Waves**, **Plasma**, **Soda fizz**, or **Falling sand**, which starts as a full block and crumbles away from the bottom, grains falling, until it is gone at zero. Paused, the bar goes still and dims. At zero it plays a calm ending for about 18 seconds, never brighter than your brightness setting: **Ripples** (a drop falls and rings spread across both modules, three times, each softer), **Tide** (water washes in, draws back, comes in once more and settles), **Swell** (a soft band of light rolls up both modules and back down, three times), **Clouds** (clouds fill both modules and slowly brighten and dim), **Starfield UFO** (a UFO spins at the top of each module and lowers a bright beam to the bottom and back, among shimmering stars), **Helix** (the helix fills both modules and pulses) or **Soda fizz** (the fizz bar comes back and its bubbles get busy, slow down, and get busy again). Then a dim "00" breathes until you press Dismiss, or for 2 minutes, and the modules fade back to what they showed before. From a terminal or a keyboard shortcut: `--timer 25m`, `--timer pause`, `--timer stop`. **Sound** picks what plays while the ending plays (press ▶ to hear it).
- A **clock alarm** (on the **Timer and alarm** tab). Tick **Alarm at**, set the time, and pick the days (**Every day**, **Monday to Friday**, **Saturday and Sunday**, or **Once**, which turns itself off after ringing). At that time one of the timer's endings plays over both modules, again and again, with its sound, until you press **Stop alarm** or **Snooze 9 min**, or for 10 minutes at most. It rings over a locked screen and over the battery saver. **Test** rings it now.
- **Alarm sounds** for the timer and the alarm, with one **Volume** for both: **Chime**, **Bell**, **Beeps** and **Soft pulse**, and sounds that go with the endings: **Water drops** (Ripples), **Waves** (Tide), **Swell**, **Wind** (Clouds), **UFO** (Starfield UFO), **Arpeggio** (Helix) and **Bubbles** (Soda fizz). **Matches the animation** picks the ending's own sound. Every sound is made by the app's own code from sine waves and filtered noise (`SoundSynth`), so there are no sound files and nothing from anyone else to license; they are under this project's licence like the rest of the code.
- RuneLite readings: **Hitpoints**, **Prayer** and **XP to next level** (for the skill that last gained XP). For now these come from the **ESP32 XP Tracker** plugin on the RuneLite Plugin Hub, which serves them on this computer at `http://127.0.0.1:8080/update`. Install it from RuneLite's Plugin Hub and set **RuneLite port** in the window if you changed its Server Port. Without the plugin, or when logged out, the readings show "--". The plugin only starts sending once it sees you log in, so if you turn it on while already in the game, log out and back in (hopping worlds also works). It has no run energy or special attack. Note that plugin listens on your whole network, not only this computer.
- Each reading can be drawn in one of fourteen styles:
  - **Flames:** a bar that fills from the bottom, with flames flickering along its top. The higher the reading, the taller and wilder the flames, with sparks above 80 %. The row the bar's top passes through is lit by how much of it the bar covers, so the bar glides instead of stepping a row at a time.
  - **Dashboard:** a 90s car dashboard readout. A two-digit number sits at the top, and below it a stack of segments, each flush right and longer than the one below, lights up like a tachometer. Unlit segments glow faintly, and the number blinks above 90 % for readings where that is a warning, such as memory or temperature (not for Hitpoints, Prayer, XP, battery or Wi-Fi). "--" means this computer has no such sensor.
  - **Rain:** a tank of water that fills from the bottom, with a gently rippling two-row surface. Raindrops, each a bright pixel with one dim pixel trailing it, fall one row per display update and splash into the water. The fuller the tank, the more drops fall.
  - **Waterfall:** the last 34 seconds, one row a second. The newest row is at the top and older rows fall down the module like water, dimmer as they age. In each row the reading is how far a line reaches across from the left, so a spike stays in view for half a minute.
  - **Helix bar**, **Clouds bar**, **Stripes bar**, **Plasma bar** and **Waves bar:** the animation of the same name plays inside a bar that rises and falls with the reading. A bright line marks the top of the bar, and every pixel inside it glows at least faintly, so the level reads at a glance even where the animation is dark. The Helix bar is the exception: it plays on a dark background, just like the Helix animation. The two modules play out of step, like the animations themselves.
  - **Soda fizz bar:** a glass of soda filled to the reading. Bubbles rise from the bottom and pop on the foam at the top, and the fuller it is, the more it fizzes.
  - **Lightning bar:** a jagged bolt crackles from the bottom up to the reading five times a second, and the bar glows after each strike. Above 25 % it starts to fork, and it forks more the higher the reading.
  - **Equalizer bar:** nine columns bounce like a stereo's meter, each with a peak dot that falls back. The columns always average out to the reading, and a dim line across marks the reading itself.
  - **Starfield bar:** still stars in the dark under a line at the reading. Each one shimmers slowly brighter and dimmer, and now and then one fades out as a new one appears somewhere else. A shooting star crosses now and then.
  - **Vine bar:** a vine climbs to the reading against a dark background, with leaves swaying along it. The bud at its tip marks the level and opens into a flower above 80 %.
  - **Still bars:** ten bars where only the level moves, calm to look at:
    - **Pillar:** a column with a wide top and base and two grooves down it.
    - **Segments:** stacked blocks with gaps, like a stereo meter; the empty blocks glow faintly above.
    - **Thermometer:** a thin tube with a bulb at the bottom and a tick at each quarter.
    - **Glass tube:** a faint outline of the whole bar, filled up to the level.
    - **Gradient:** brightest at the level, fading toward the bottom.
    - **Bricks:** a wall of staggered bricks built up to the level.
    - **Dots:** an even grid of dots.
    - **Zones:** dim up to 60 %, brighter up to 85 %, brightest above, with a mark where each zone starts.
    - **3D column:** lit on the left and shaded on the right, so it looks round.
    - **Tower:** wide at the bottom and narrower as it climbs, with a light at the tip.
- Under the style, two boxes for any single reading:
  - **Icon** puts a small picture of the reading at the top of the module (a chip for CPU, a thermometer, a fan, arrows for network, a battery, a lightning bolt for watts, a heart for Hitpoints, D and I for the GPUs, and a small D beside the dGPU's memory, temperature and power), so you can tell what a bar is without the window. The bar is drawn a little shorter under it.
  - **Peak line** draws a dim line at the highest value of the last 30 seconds, so a short spike stays visible after it passes. On the dashboard it lights the peak's segment dimly. The waterfall already shows its history, so it has no peak line.
- **CPU cores (heatmap)**: every CPU thread at once. Each column is a core (the Framework 16's 16 threads make 8 columns, each the average of a core's two threads), each row is half a second, the newest at the bottom, and brightness is load. A game shows as a few bright columns; a compile lights the whole module. Linux only (from `/proc/stat`).
- **Network: upload over download** and **Disk: write over read** show a pair on one module, mirrored from the middle: the outgoing reading grows up toward a small up arrow, the incoming one grows down toward a down arrow, and two dark rows keep them apart. Each bar's tip is lit by its fraction, so the bars glide. An arrow dims when its reading isn't available.
- **Compact: two readings** puts two narrow flame bars on one module, so two modules can show four readings and one module can show two. Choose it in the side's **Shows** menu, then pick the reading for each bar in the two menus below it.
- **Auto: rotate readings** cycles one side through CPU, memory, temperature, the GPUs, fan, network and battery (whichever this computer has), a few seconds each (set **Rotate every** right under it). When both sides rotate, the right one starts half way round. **Auto: show what's unusual** shows CPU while things are calm and switches to whatever is out of the ordinary: a hot CPU or GPU (85 °C or more), CPU above 85 %, memory above 90 %, the dGPU working, a loud fan, a nearly full disk, or the battery at 20 % or less while unplugged. A pick stays up for at least 10 seconds so it doesn't flicker. Both show the reading's icon, in the side's style, and the window says which reading is up.
- **Animations**: 20 built-in animations a side can play, also on the lock screen: Breathing, Waves, Rain, Starfield, Twinkle, Embers, Code rain, Plasma, Lava lamp, Aurora, Bouncing ball, Comet, Ripples, Stripes, Tunnel, Helix, Clouds, Life (Conway's Game of Life, reseeded every half minute), Pendulums and Heartbeat. The two modules play the same animation out of step, so the pair doesn't look mirrored. **Speed** on the Animations tab sets how fast they all play, from 25 % to 300 %.
- An **animation maker** (Animations tab, **New animation…**): draw on a 9×34 grid at the brightness you pick (pencil, eraser, fill, or Alt-click to pick up a pixel's brightness), add, duplicate, delete and reorder frames, move or mirror a frame, and see the previous frame faintly while you draw the next. Set how long each frame shows and whether it **Loops** or **Bounces** (forward then back), and watch it play as you work. Undo and redo with Ctrl+Z and Ctrl+Y, save with Ctrl+S. Saved animations appear as "Mine: …" in a side's Animations menu and in the lock screen's menu. Each is a small text file in the `animations` folder next to the settings (`~/.config/frame-matrix-control/animations` on Linux), one line per row of levels from 0 to 255, so it can be shared or edited by hand.
- **Screen locked** (on the Animations tab): what the modules do while the screen is locked. **Keep as is**, **Turn off**, or **Play an animation**, any of the 20, drawn dimmer so a dark room stays dark. The app asks logind whether the session is locked (`loginctl`), which KDE Plasma reports, and falls back to the desktop's screen saver over D-Bus. On Windows it watches for the lock screen (`LogonUI.exe`, listed by `tasklist`). A running timer still shows while locked.
- **Follow room light** dims the modules in a dark room, using the Framework 16's ambient light sensor (from `/sys/bus/iio` on Linux, or Windows' sensor API through a small PowerShell reader on Windows); Brightness stays the most they get, and the change is gradual. The window shows the light the sensor reads.
- RuneLite extras: **XP drops** shows the XP gained, digit over digit, rising from the bottom edge to just under a small symbol for the skill and then fading, after a short flash around the edge, on the side showing a RuneLite reading (or the right side when neither does). **Warn below N % HP or Prayer** pulses the edge of both modules while Hitpoints is low (the whole edge, about once a second) or Prayer is low (the top and bottom rows, slower). Set it to 0 to turn the warning off.
- Tabs for the settings: **Display** with Brightness (how bright the brightest pixels are), Contrast (how much darker the dim pixels are; 0 is the original look), the battery saver and room light; **System monitoring** with auto mode; **OSRS** with the RuneLite port, XP drops and the warning; **Animations** with the screen lock and speed; and **Timer**. Raise Contrast if dim pixels look nearly as bright as lit ones on your panels. The preview in the window follows both sliders.
- An Identify button that shows L and R on the modules, and a Swap sides button.
- Closing the window keeps the displays running. Opening the app again brings the window back; Quit turns the displays off and stops the app.
- Finds the LED Matrix modules (USB `32AC:0020`) and works out which is left and which is right.
- Listens on `127.0.0.1:18765` for frames from local apps and draws them. See [PROTOCOL.md](PROTOCOL.md).
- Handles the firmware's quirks: a 5 ms gap between writes (both modules are written in turn, so they update together about 10 times a second), a resend every 20 s so the modules don't fall asleep, and sleep after 30 s with no frames.
- Dims in software with a gamma curve (default peak 51, floor 3, gamma 2.2), with the modules' own brightness at 255. Contrast steepens the curve up to gamma 5 and lowers the floor to 1, which pushes dim pixels darker and leaves the brightest where Brightness put them.

## Run it

Needs Java 21.

```sh
sudo cp 70-frame-matrix-control.rules /etc/udev/rules.d/
sudo udevadm control --reload && sudo udevadm trigger
java -jar frame-matrix-control-<version>-all.jar
```

[dist/frame-matrix-control.service](dist/frame-matrix-control.service) is a systemd user service that starts the jar at login; the steps are at the top of the file.

### Arch, CachyOS and other Arch-based systems

The package isn't on the AUR yet, because the AUR isn't taking new accounts for now. Until it is, build the same package from this repository. It downloads the jar from the latest release listed in the PKGBUILD and installs a menu entry, the udev rule and the systemd user service:

```sh
git clone https://github.com/AppleSeedTrees/Frame_Matrix_Control.git
cd Frame_Matrix_Control/packaging/aur
makepkg -si
sudo udevadm control --reload && sudo udevadm trigger
```

To update, run `git pull` in the clone and `makepkg -si` again. Then start it with `frame-matrix-control`.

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

Run `frame-matrix-control` (Arch package), `/opt/frame-matrix-control/bin/frame-matrix-control` (.deb or .rpm) or `java -jar frame-matrix-control-<version>-all.jar` with one of these:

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
