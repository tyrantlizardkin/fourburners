# Existing brand artwork integration

User-approved scope: complete task 31 independently of the rest of M6. Follow spec section 11.5 and `plans/brand/README.md`.

- Convert the supplied lockup, mark and simplified color/monochrome icons with Android's Svg2Vector converter. Stop if conversion reports unsupported features or fails visual comparison with the supplied previews; preserve path geometry and colors.
- Show the transparent lockup at 190 dp on Empty with its intrinsic aspect ratio and accessible app name.
- Add an adaptive launcher icon with artwork within the safe zone, dark background and monochrome layer derived from the monochrome SVG's light shapes.
- Add a dark launch theme with the supplied mark; preserve the dark background before Android 12 and restore the existing Activity theme after launch.
- Build debug APK, run existing JVM tests and lint, install on the connected Pixel 6a, inspect home/launcher/splash, and record verification. Keep the existing M5 changes intact and leave the combined checkout uncommitted.
