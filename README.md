# Frame Matrix Control

An open-source desktop app for the Framework Laptop 16 LED Matrix modules. It shows PC stats, fan speeds and more on the left and right modules, and lets other local apps, such as a RuneLite plugin, draw on them through a paired local API.

**Status:** early work. The app has a window with a live preview, PC readings (CPU, memory, temperature, fan speed, network, both GPUs), an ocean countdown timer, a clock, and the connection for apps such as the RuneLite plugin. The paired API comes next.

![The Frame Matrix Control window](docs/window.png) ![CPU flames and memory dashboard](docs/cpu-memory.png)

## What it does today

- A window with a live preview of both modules. Pick what each side shows in two menus: first the group (**System monitoring**, **OSRS**, **Animations** or **Other**), then what in it: a PC reading, a RuneLite reading or the images the RuneLite plugin sends, one of 20 animations, a clock, or off.
- PC readings: CPU usage, memory usage, CPU temperature (from this computer's idle temperature up to 100 °C), fan speed (against the fastest seen, at least 4000 RPM; the number is in hundreds of RPM), and network traffic (auto-scaled like Windows Task Manager to the busiest moment of the last minute; the number is the % of that scale). Only adapters with real hardware behind them count, so Docker and VM bridges don't count the same traffic twice. The window shows the exact reading under each side.
- More readings, from plain files Linux keeps under `/sys` and `/proc` (none need root):
  - **Battery charge** and **Battery power** (watts going in or out). On the Display tab, **Battery saver** can dim the modules to half or turn them off once the charger is unplugged and the charge is that low. A timer you started still shows.
  - **Network: download** and **Network: upload**, each scaled like the network reading, and **Wi-Fi signal** (link quality, with the dBm in the window).
  - **Disk activity** (read plus write on the physical disks, scaled to the busiest moment of the last minute), **Disk: read** and **Disk: write** on their own, and **Disk space used** on the disk your home folder is on. On Btrfs the free space is the kernel's estimate, which is close on a single-disk laptop.
  - **CPU clock speed**: the average of all cores against the fastest the CPU can go; the dashboard shows hundreds of MHz. The window also shows the fastest core and the power profile from KDE's battery menu (power save, balanced or performance).
- **GPU: dGPU memory**, **dGPU temperature** (with the hotspot in the window) and **dGPU power (watts)**, read only while the dGPU is awake, so they never wake it.
- GPU readings for the Framework 16's two graphics chips: the **dGPU** (the Radeon RX 7700S graphics module) and the **iGPU** (the Radeon 780M in the processor, which drives the screen). Show either one in any style, or pick **GPU: dGPU over iGPU** to see both on one module: the dGPU in the top half and the iGPU in the bottom half, each drawn in the side's style (Flames, Dashboard, Rain or Waterfall), with a tiny D at the top and I at the bottom, so it is easy to see which one a game is using. When Linux has powered the dGPU down to save battery, its half goes dark with a dotted line, and the app never wakes it to read it: it checks the card's power state first and reads nothing else while it sleeps, and leaves an idle card alone long enough for it to go back to sleep. The readings come from the amdgpu driver in `/sys/class/drm`, so they are Linux only. `--sensors` lists which card is which.
- An **ocean countdown timer**. Set the minutes in the window (or pick 5, 15 or 25) and press Start. The timer has its own tab in the window, and the tab shows the time left while it runs. While it runs it takes over both modules: the left one is water that drains from the top to the bottom with a rippling surface, and the right one shows the minutes over the seconds (or untick **Time left on the right module** to have both drain together). Paused, the water goes still and dims. At zero it plays a calm ending for about 18 seconds, never brighter than your brightness setting: **Ripples** (a drop falls and rings spread across both modules, three times, each softer), **Tide** (water washes in, draws back, comes in once more and settles) or **Swell** (a soft band of light rolls up both modules and back down, three times). Then a dim "00" breathes until you press Dismiss, or for 2 minutes, and the modules fade back to what they showed before. From a terminal or a keyboard shortcut: `--timer 25m`, `--timer pause`, `--timer stop`.
- RuneLite readings: **Hitpoints**, **Prayer** and **XP to next level** (for the skill that last gained XP). For now these come from the **ESP32 XP Tracker** plugin on the RuneLite Plugin Hub, which serves them on this computer at `http://127.0.0.1:8080/update`. Install it from RuneLite's Plugin Hub and set **RuneLite port** in the window if you changed its Server Port. Without the plugin, or when logged out, the readings show "--". It has no run energy or special attack. Note that plugin listens on your whole network, not only this computer.
- Each reading can be drawn in one of four styles:
  - **Flames:** a bar that fills from the bottom, with flames flickering along its top. The higher the reading, the taller and wilder the flames, with sparks above 80 %. The row the bar's top passes through is lit by how much of it the bar covers, so the bar glides instead of stepping a row at a time.
  - **Dashboard:** a 90s car dashboard readout. A two-digit number sits at the top, and below it a stack of segments, each flush right and longer than the one below, lights up like a tachometer. Unlit segments glow faintly, and the number blinks above 90 %. "--" means this computer has no such sensor.
  - **Rain:** a tank of water that fills from the bottom, with a gently rippling two-row surface. Raindrops, each a bright pixel with one dim pixel trailing it, fall one row per display update and splash into the water. The fuller the tank, the more drops fall.
  - **Waterfall:** the last 34 seconds, one row a second. The newest row is at the bottom and older rows climb up the module, dimmer as they age. In each row the reading is how far a line reaches across from the left, so a spike stays in view for half a minute.
- Under the style, two boxes for any single reading:
  - **Icon** puts a small picture of the reading at the top of the module (a chip for CPU, a thermometer, a fan, arrows for network, a battery, a lightning bolt for watts, a heart for Hitpoints, D and I for the GPUs, and a small D beside the dGPU's memory, temperature and power), so you can tell what a bar is without the window. The bar is drawn a little shorter under it.
  - **Peak line** draws a dim line at the highest value of the last 30 seconds, so a short spike stays visible after it passes. On the dashboard it lights the peak's segment dimly. The waterfall already shows its history, so it has no peak line.
- **CPU cores (heatmap)**: every CPU thread at once. Each column is a core (the Framework 16's 16 threads make 8 columns, each the average of a core's two threads), each row is half a second, the newest at the bottom, and brightness is load. A game shows as a few bright columns; a compile lights the whole module. Linux only (from `/proc/stat`).
- **Network: upload over download** and **Disk: write over read** show a pair on one module, mirrored from the middle: the outgoing reading grows up toward a small up arrow, the incoming one grows down toward a down arrow, and two dark rows keep them apart. Each bar's tip is lit by its fraction, so the bars glide. An arrow dims when its reading isn't available.
- **Compact: two readings** puts two narrow flame bars on one module, so two modules can show four readings and one module can show two. Choose it in the side's **Shows** menu, then pick the reading for each bar in the two menus below it.
- **Auto: rotate readings** cycles one side through CPU, memory, temperature, the GPUs, fan, network and battery (whichever this computer has), a few seconds each (set **Rotate every** on the System monitoring tab). When both sides rotate, the right one starts half way round. **Auto: show what's unusual** shows CPU while things are calm and switches to whatever is out of the ordinary: a hot CPU or GPU (85 °C or more), CPU above 85 %, memory above 90 %, the dGPU working, a loud fan, a nearly full disk, or the battery at 20 % or less while unplugged. A pick stays up for at least 10 seconds so it doesn't flicker. Both show the reading's icon, in the side's style, and the window says which reading is up.
- **Animations**: 20 built-in animations a side can play, also on the lock screen: Breathing, Waves, Rain, Starfield, Twinkle, Embers, Code rain, Plasma, Lava lamp, Aurora, Bouncing ball, Comet, Ripples, Stripes, Tunnel, Helix, Clouds, Life (Conway's Game of Life, reseeded every half minute), Pendulums and Heartbeat. The two modules play the same animation out of step, so the pair doesn't look mirrored. **Speed** on the Animations tab sets how fast they all play, from 25 % to 300 %.
- **Screen locked** (on the Animations tab): what the modules do while the screen is locked. **Keep as is**, **Turn off**, or **Play an animation**, any of the 20, drawn dimmer so a dark room stays dark. The app asks logind whether the session is locked (`loginctl`), which KDE Plasma reports, and falls back to the desktop's screen saver over D-Bus. A running timer still shows while locked.
- **Follow room light** dims the modules in a dark room, using the Framework 16's ambient light sensor (from `/sys/bus/iio`); Brightness stays the most they get, and the change is gradual. The window shows the light the sensor reads.
- RuneLite extras: **XP drops** shows the XP gained, digit over digit, rising and fading with a short flash around the edge, on the side showing a RuneLite reading (or the right side when neither does). **Warn below N % HP or Prayer** pulses the edge of both modules while Hitpoints is low (the whole edge, about once a second) or Prayer is low (the top and bottom rows, slower). Set it to 0 to turn the warning off.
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
./gradlew build
java -jar build/libs/frame-matrix-control-0.8.0-all.jar              # open the window
java -jar build/libs/frame-matrix-control-0.8.0-all.jar --background # run without the window
java -jar build/libs/frame-matrix-control-0.8.0-all.jar --list       # list the modules found
java -jar build/libs/frame-matrix-control-0.8.0-all.jar --sensors    # print the PC readings for 5 seconds
java -jar build/libs/frame-matrix-control-0.8.0-all.jar --timer 25m  # start a 25 minute timer in the running app
java -jar build/libs/frame-matrix-control-0.8.0-all.jar --timer stop # stop it, or dismiss its ending
```

On Linux, install the udev rule in [`dist/`](dist/) so the app can open the modules without joining the `uucp` or `dialout` group, and use the systemd user service there to start it at login.

## License

[MIT](LICENSE)
