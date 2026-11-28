# Sony LUT Studio V0.8

Android photo editing and optional LUT color-grading app. Package: `com.sonylut.studio`.

## V0.8 development build

This source is based on the V0.7 source that the user reported as verified. It preserves the V0.7 project structure, launcher logo, bundled LUTs, photo browser, settings, output-folder workflow, custom LUT management, and existing 16-bit PNG/JPEG export choices.

### New in V0.8

- **LUT is optional**: photos can be edited and exported without selecting or applying a LUT. The `不使用 LUT · 仅修图` action clears the active LUT and runs the edit-only path.
- **Basic photo adjustments**: exposure (EV), contrast, highlights, shadows, whites, blacks, temperature, tint, vibrance and saturation.
- **Tone curve controls**: master RGB and per-channel red/green/blue S-curve strength controls. These are compact parametric curves, not yet a draggable multi-point curve graph.
- **Color grading**: shadow, midtone and highlight hue/strength controls (lightweight split-toning implementation).
- **Crop and rotate**: original, 1:1, 4:3, 3:2, 16:9 and 9:16 centered crop ratios; 90-degree rotation steps.
- **Per-photo edit recipes**: parameters are stored in SharedPreferences keyed by the photo URI hash and restored when that photo is loaded again.
- **Processing order**: base photo adjustments are applied before the optional 3D LUT.
- **Export**: full-resolution source is decoded again for export; edit-only export works with PNG or JPEG.

### Important implementation notes / limitations

- Android input decode remains `ARGB_8888`; this is not a true 10/12/16-bit source workflow.
- The current edit processor computes in Float32 but materializes an `ARGB_8888` bitmap before PNG encoding. The 16-bit PNG file stores expanded 8-bit channel values (x257), so this V0.8 development build does **not** preserve fractional Float32 precision into the 16-bit PNG samples. This needs a direct Float32-to-16-bit scanline encoder in a follow-up hardening pass before claiming a high-precision 16-bit output path for edited images.
- Tone curves are parametric S-curve strength controls, not arbitrary editable control points.
- Color grading is a lightweight split-toning approximation; it is not a full color-wheel implementation.
- HSL per-color mixer and batch-copy/sync of edit recipes are not included in this first V0.8 development package yet.
- Temperature/tint are approximate RGB multipliers in linear light, not camera-raw white balance reconstruction.
- Crop uses a centered crop for the chosen aspect ratio; freehand crop framing/drag handles are not implemented yet.
- Original ICC profile preservation is not implemented. Processing assumes sRGB working values.

## Build

GitHub Actions workflow: `.github/workflows/android-apk.yml`

- `versionCode = 9`
- `versionName = 0.8`
- Expected Actions artifact name: `SonyLUTStudio-V0.8-debug`

Push to `main`, `master`, `v0.7-dev`, or `v0.8-dev`, or run the workflow manually. The source package itself has not been verified with a full Android Gradle build in this environment.

## Suggested device test checklist

1. Import a photo and open the editor; verify edit-only mode without selecting any LUT.
2. Adjust exposure, contrast, highlights/shadows, white balance and saturation; apply and compare with the original by holding the preview.
3. Select `不使用 LUT · 仅修图`, export PNG and JPEG, and verify both output files.
4. Select a LUT and confirm the order is basic edits first, LUT second.
5. Test all crop ratios and 90-degree rotations; verify exported orientation and dimensions.
6. Reopen the same photo and verify its edit values are restored.
7. Test a large full-resolution photo for memory stability and export duration.
8. Confirm existing V0.7 LUT browser, custom LUT import, folder browser, settings and export history still work.

## Preserved V0.7 assets

Five bundled `.cube` LUTs and the V0.7 launcher/app logo remain in the project.
