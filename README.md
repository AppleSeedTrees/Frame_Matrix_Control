# Frame Matrix Control

An open-source desktop app for the Framework Laptop 16 LED Matrix modules. It shows PC stats, fan speeds and more on the left and right modules, and lets other local apps, such as a RuneLite plugin, draw on them through a paired local API.

**Status:** early work. This first version is the background service that drives the modules, moved over from the RuneLite LED Matrix helper. The GUI, built-in PC stats and the paired API come next.

## What it does today

- Finds the LED Matrix modules (USB `32AC:0020`) and works out which is left and which is right.
- Listens on `127.0.0.1:18765` for frames from local apps and draws them. See [PROTOCOL.md](PROTOCOL.md).
- Handles the firmware's quirks: a 5 ms gap between writes, a resend every 20 s so the modules don't fall asleep, and sleep after 30 s with no frames.
- Dims in software with a gamma 2.2 curve (default peak 51, floor 3), with the modules' own brightness at 255.

## Run it

Needs Java 21.

```sh
./gradlew build
java -jar build/libs/frame-matrix-control-0.1.0-all.jar            # run in the foreground
java -jar build/libs/frame-matrix-control-0.1.0-all.jar --list     # list the modules found
java -jar build/libs/frame-matrix-control-0.1.0-all.jar --identify # show L and R for 5 seconds
java -jar build/libs/frame-matrix-control-0.1.0-all.jar --swap-sides
```

On Linux, install the udev rule in [`dist/`](dist/) so the app can open the modules without joining the `uucp` or `dialout` group, and use the systemd user service there to start it at login.

## License

[MIT](LICENSE)
