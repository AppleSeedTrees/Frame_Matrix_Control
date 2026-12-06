# Frame Matrix Control

An open-source desktop app for the Framework Laptop 16 LED Matrix modules. It shows PC stats, fan speeds and more on the left and right modules, and lets other local apps, such as a RuneLite plugin, draw on them through a paired local API.

**Status:** early work. The app has a window with a live preview, PC readings (CPU, memory, temperature, fan speed, network), a clock, and the connection for apps such as the RuneLite plugin. The paired API comes next.

![The Frame Matrix Control window](docs/window.png) ![CPU flames and memory dashboard](docs/cpu-memory.png)

## What it does today

- A window with a live preview of both modules. Pick what each side shows: images from apps (such as the RuneLite plugin), a PC reading, a clock, or off.
- PC readings: CPU usage, memory usage, CPU temperature (from this computer's idle temperature up to 100 °C), fan speed (against the fastest seen, at least 4000 RPM; the number is in hundreds of RPM), and network traffic (auto-scaled like Windows Task Manager to the busiest moment of the last minute; the number is the % of that scale). The window shows the exact reading under each side.
- RuneLite readings: **Hitpoints**, **Prayer** and **XP to next level** (for the skill that last gained XP). For now these come from the **ESP32 XP Tracker** plugin on the RuneLite Plugin Hub, which serves them on this computer at `http://127.0.0.1:8080/update`. Install it from RuneLite's Plugin Hub and set **RuneLite port** in the window if you changed its Server Port. Without the plugin, or when logged out, the readings show "--". It has no run energy or special attack. Note that plugin listens on your whole network, not only this computer.
- Each reading can be drawn in one of three styles:
  - **Flames:** a bar that fills from the bottom, with flames flickering along its top. The higher the reading, the taller and wilder the flames, with sparks above 80 %.
  - **Dashboard:** a 90s car dashboard readout. A two-digit number sits at the top, and below it a stack of segments, each flush right and longer than the one below, lights up like a tachometer. Unlit segments glow faintly, and the number blinks above 90 %. "--" means this computer has no such sensor.
  - **Rain:** a tank of water that fills from the bottom, with a gently rippling two-row surface. Raindrops, each a bright pixel with one dim pixel trailing it, fall one row per display update and splash into the water. The fuller the tank, the more drops fall.
- **Compact: two readings** puts two narrow flame bars on one module, so two modules can show four readings and one module can show two. Choose it in the side's **Shows** menu, then pick the reading for each bar in the two menus below it.
- A brightness slider, an Identify button that shows L and R on the modules, and a Swap sides button.
- Closing the window keeps the displays running. Opening the app again brings the window back; Quit turns the displays off and stops the app.
- Finds the LED Matrix modules (USB `32AC:0020`) and works out which is left and which is right.
- Listens on `127.0.0.1:18765` for frames from local apps and draws them. See [PROTOCOL.md](PROTOCOL.md).
- Handles the firmware's quirks: a 5 ms gap between writes (both modules are written in turn, so they update together about 10 times a second), a resend every 20 s so the modules don't fall asleep, and sleep after 30 s with no frames.
- Dims in software with a gamma 2.2 curve (default peak 51, floor 3), with the modules' own brightness at 255.

## Run it

Needs Java 21.

```sh
./gradlew build
java -jar build/libs/frame-matrix-control-0.6.0-all.jar              # open the window
java -jar build/libs/frame-matrix-control-0.6.0-all.jar --background # run without the window
java -jar build/libs/frame-matrix-control-0.6.0-all.jar --list       # list the modules found
java -jar build/libs/frame-matrix-control-0.6.0-all.jar --sensors    # print the PC readings for 5 seconds
```

On Linux, install the udev rule in [`dist/`](dist/) so the app can open the modules without joining the `uucp` or `dialout` group, and use the systemd user service there to start it at login.

## License

[MIT](LICENSE)
