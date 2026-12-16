# Pixel Camera patches

Added 2026-12-16. Goal: on Logan's Pixel 9, the camera thumbnail opens the system default
gallery (Ente Photos) instead of demanding Google Photos, plus the Pixel 11 feature backports.

## Where the code comes from

| Folder (`patches/.../pixelcamera/`) | Source | Pinned at | License |
|---|---|---|---|
| `gallery/`, `extensions/pixelcamera/` | [Gamer92000/pixelcamera-patches](https://github.com/Gamer92000/pixelcamera-patches), 11.x gate shape from [matteomorganti/pixel10pro-camera-patches](https://github.com/matteomorganti/pixel10pro-camera-patches) | `8d45074` (v1.0.4) / `7c1dbf8` (v0.1.0) | GPL-3.0-or-later |
| `addme/` | Gamer92000/pixelcamera-patches | `8d45074` | GPL-3.0-or-later |
| `looks/`, `quickaccess/`, `creator/`, `portrait/`, `photosaving/`, `clone/`, `PixelCameraPatchUtils.kt`, `patches/src/main/resources/*.dex` | matteomorganti, who took them from [Akshayykadam/Pixel-Camera](https://github.com/Akshayykadam/Pixel-Camera) `10b75fa` | `7c1dbf8` | GPL-3.0-only |
| `docs/pixelcamera-reference/` | matteomorganti `reference/` (smali source of `TomteInitHelper.dex`) | `7c1dbf8` | GPL-3.0-only |

`PortraitControllers.dex` and `QuickAccessControllers.dex` hold Pixel Camera classes (Google's
code) modified by Akshayykadam. They are not original GPL code; we ship them as the two upstreams do.

Left out: matteomorganti's "Use Morphe Google Photos" (we use the system gallery instead),
Akshayykadam's 11.3 "Custom Looks Beta" (it swaps the app's whole DEX files for prebuilt ones,
which we can't review).

## What changed here

- `shared/Constants.kt`: two compatibility sets.
  - `COMPATIBILITY_PIXEL_CAMERA` (gallery, lock-screen gallery, Add Me): 11.1.040 and 10.4.117
    (verified upstream), 11.3.038 builds experimental. These patches find code by structure.
  - `COMPATIBILITY_PIXEL_CAMERA_11_1` (everything else): exactly 11.1.040.982810059.19. These
    hook obfuscated class names and fail on purpose on any other build.
- `gallery/`: "Use third-party gallery" handles both the 10.4 gate (inline `PackageManager`
  calls) and the 11.x gate (helper class), and is on by default again.
- "Pixel 10 Photo Saving Fix" is off by default (Pixel 10 only).

## Patching on the phone (Pixel 9)

1. Get the official Pixel Camera **11.1.040.982810059.19** APKM (all features), or another listed
   version for the gallery and Add Me patches only.
2. In Morphe Manager use Flyboy Patches only (see PROCESS.md section 4).
3. Keep the Pixel Camera defaults: Use third-party gallery, Run Add Me without the EdgeTPU,
   Camera Looks, Quick Access, Creator Suite, Portrait fix, and **Pixel Camera Clone (Non-Root)**
   (package `com.google.android.GoogleCamera.morphe`; Looks needs exactly that name).
   Leave "Clone app" off, since it would rename a second time.
4. On a version other than 11.1.040, use **Clone app** instead, with both "Update permissions" and
   "Update providers" on, or the install fails with `INSTALL_FAILED_DUPLICATE_PERMISSION`.
5. Set Ente as the default for opening images. The thumbnail sends a plain "view this image" intent.
6. Leave "Use third-party gallery on lock screen" off: a third-party gallery can show the whole
   library without unlocking.

## Status

Not yet tested on Logan's Pixel 9. Upstream verification: gallery on 10.4.117 (Pixel 10 Pro XL,
end to end); all 11.1 patches applied by the CLI (no device run by matteomorganti); Akshayykadam
lists the Pixel 9 as verified for Looks, Quick Access and Creator Suite.

## Moving to a newer Pixel Camera

The gallery and Add Me patches usually only need a new `AppTarget`: run
`python3 -I tools/verify_fingerprints.py base.apk` from Gamer92000's repo on the new base.apk.
The 11.1 backports need every obfuscated name re-mapped; check whether Akshayykadam or
matteomorganti ported them first.
