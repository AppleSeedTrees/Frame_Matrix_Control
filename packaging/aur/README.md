# AUR package

`PKGBUILD` installs Frame Matrix Control on Arch, CachyOS and other Arch-based
systems from the jar on the GitHub Release, with a menu entry, the udev rule
and a systemd user service. It needs Java 21 or newer (`jre21-openjdk` or
later); if `java -version` shows an older one, pick a newer default with
`sudo archlinux-java set java-21-openjdk`.

## Try it locally

After a release such as `v0.9.0` is on GitHub:

```sh
cd packaging/aur
updpkgsums                      # fills in the checksums of the release files
makepkg -si                     # builds and installs the package
sudo udevadm control --reload && sudo udevadm trigger
```

## Publish it to the AUR

Publishing needs your own AUR account, so this is a step for you:

The AUR stopped taking new accounts after a wave of malware uploads in 2026, and hadn't reopened sign-ups as of December 2026. Until it does, people on Arch can use **Try it locally** above.

1. Make an account at https://aur.archlinux.org/register and add your SSH public key under **My Account**.
2. Clone the empty package: `git clone ssh://aur@aur.archlinux.org/frame-matrix-control-bin.git`
3. Copy `PKGBUILD` into it, then run `updpkgsums` and `makepkg --printsrcinfo > .SRCINFO`.
4. `git add PKGBUILD .SRCINFO`, commit, and `git push`.

For each new release, change `pkgver`, set `pkgrel=1`, and repeat step 3 and 4.
