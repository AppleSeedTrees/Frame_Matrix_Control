# Local API (pre-release)

Clients, such as the RuneLite plugin, send HTTP requests to Frame Matrix Control at `http://127.0.0.1:18765` (the port is configurable on both sides). The app listens on the loopback address only. This is the protocol the first RuneLite plugin build uses; the paired `/v1/` API in the plan replaces it in milestone 4.

| Request | Body | Reply |
| --- | --- | --- |
| `POST /frame` | 617-byte frame, `Content-Type: application/octet-stream` | `204` on success, `400` if malformed |
| `POST /clear` | empty, `Content-Type: application/octet-stream` | `204`; the modules go to sleep |
| `GET /status` | none | JSON: app version, sleeping flag, connected modules and their sides |
| `POST /app/show` | empty, `Content-Type: application/octet-stream` | `204`; the running app shows its window. A second copy of the app sends this, then exits |
| `POST /timer` | the timer length in seconds as ASCII digits, such as `1500`, `Content-Type: application/octet-stream` | `204`; starts (or restarts) the countdown. `400` unless 1 to 5999 |
| `POST /timer/pause` | empty, `Content-Type: application/octet-stream` | `204`; pauses the countdown, or resumes it |
| `POST /timer/cancel` | empty, `Content-Type: application/octet-stream` | `204`; stops the countdown, or dismisses its ending, and fades back |

`GET /status` also reports the timer, such as `"timer":{"state":"running","remainingMs":754000}`. The states are `idle`, `running`, `paused`, `ending`, `done` and `fading`.

POST requests must use `application/octet-stream`, so a web page cannot send frames without a CORS preflight, which the app never approves.

Every request must also name the app in its `Host` header: `127.0.0.1`, `localhost` or `[::1]`, with the app's port. Anything else gets `403`. This stops a web page that points its own domain at 127.0.0.1 (DNS rebinding) from reaching the API. Clients that connect to `127.0.0.1` or `localhost` send a matching header already.

## Frame format

| Offset | Size | Meaning |
| --- | --- | --- |
| 0 | 2 | ASCII `LM` |
| 2 | 1 | Version, currently `1` |
| 3 | 1 | Ignored since version 0.2.0: brightness is set with the slider in the app's window. The app overwrites this byte with the slider's peak before the frame reaches the modules |
| 4 | 1 | Flags: bit 0 = swap left and right |
| 5 | 306 | Left module image |
| 311 | 306 | Right module image |

Each image is 9 columns by 34 rows, column-major: byte `x * 34 + y`, with `y = 0` at the top. Values are logical levels: 0 is off, 1 is the dimmest lit shade, 255 is the peak.

## Brightness

The app keeps the module's own brightness at 255 and does all dimming itself:

- level 0 stays off
- levels 1-255 map to floor..peak along a gamma curve, never decreasing

These defaults (peak 51, floor 3, gamma 2.2) were picked on real hardware. The Brightness slider sets the peak.

## Module behaviour the app handles

- One command per USB write with a 5 ms gap, because the firmware drops a second command in the same USB packet.
- The current frame is resent every 20 s, because the firmware sleeps after 60 s without a command.
- A side set to "From apps" goes dark when no client has sent a frame for 30 s. When both sides are dark, the modules sleep.
- Modules are found by USB ID `32AC:0020` and rescanned every 5 s while one is missing.
