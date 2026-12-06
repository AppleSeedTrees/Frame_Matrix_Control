# Frame Matrix Control

An open-source desktop app for the Framework Laptop 16 LED Matrix modules. It shows PC stats, fan speeds and more on the left and right modules, and lets other local apps, such as a RuneLite plugin, draw on them through a paired local API.

**Status:** early work. The app has a window with a live preview, a clock, and the connection for apps such as the RuneLite plugin. Built-in PC stats and the paired API come next.

![The Frame Matrix Control window](docs/window.png)

## What it does today

- A window with a live preview of both modules. Pick what each side shows: images from apps (such as the RuneLite plugin), a clock, or off.
- A brightness slider, an Identify button that shows L and R on the modules, and a Swap sides button.
- Closing the window keeps the displays running. Opening the app again brings the window back; Quit turns the displays off and stops the app.
- Finds the LED Matrix modules (USB `32AC:0020`) and works out which is left and which is right.
- Listens on `127.0.0.1:18765` for frames from local apps and draws them. See [PROTOCOL.md](PROTOCOL.md).
- Handles the firmware's quirks: a 5 ms gap between writes, a resend every 20 s so the modules don't fall asleep, and sleep after 30 s with no frames.
- Dims in software with a gamma 2.2 curve (default peak 51, floor 3), with the modules' own brightness at 255.

## Run it

Needs Java 21.

```sh
./gradlew build
java -jar build/libs/frame-matrix-control-0.2.0-all.jar              # open the window
java -jar build/libs/frame-matrix-control-0.2.0-all.jar --background # run without the window
java -jar build/libs/frame-matrix-control-0.2.0-all.jar --list       # list the modules found
```

On Linux, install the udev rule in [`dist/`](dist/) so the app can open the modules without joining the `uucp` or `dialout` group, and use the systemd user service there to start it at login.

## License

[MIT](LICENSE)
