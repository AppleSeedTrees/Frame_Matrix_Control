#!/bin/sh
# Starts Frame Matrix Control with the system's Java (21 or newer).
exec java --enable-native-access=ALL-UNNAMED -jar /usr/share/java/frame-matrix-control/frame-matrix-control.jar "$@"
