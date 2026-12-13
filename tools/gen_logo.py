#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""Generate the WaveGuest launcher and boot marks."""
from pathlib import Path

root = Path(__file__).resolve().parents[1]
wave = "M 28,56 L 38,56 L 46,37 L 58,71 L 67,51 L 80,51"
for name, color in [("foreground", "#75e7cc"), ("monochrome", "#ffffff")]:
    xml = f'''<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="{wave}" android:strokeColor="{color}"
        android:strokeWidth="4" android:strokeLineCap="round" android:strokeLineJoin="round" />
</vector>
'''
    (root / f"app/res/drawable/ic_launcher_{name}.xml").write_text(xml)
svg = f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <rect width="108" height="108" rx="22" fill="#16292c"/>
  <path d="{wave}" fill="none" stroke="#75e7cc" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"/>
</svg>
'''
for folder in ("assets", "site"):
    for name in ("logo", "boot"):
        (root / folder / f"idroid-{name}.svg").write_text(svg)
