// SPDX-License-Identifier: GPL-3.0-or-later

package dev.waveguest.panel;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

final class BootAnimation {
    static final float INTRO = 1.0f;
    static final float WIDTH = 176, TOP = -66, BOTTOM = 66;
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wave = new Path();

    BootAnimation() {
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(12);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        stroke.setColor(0xff75e7cc);
        wave.moveTo(-78, 8);
        wave.lineTo(-45, 8);
        wave.lineTo(-23, -44);
        wave.lineTo(13, 44);
        wave.lineTo(34, -8);
        wave.lineTo(78, -8);
    }

    void draw(Canvas canvas, float x, float y, float unit, float seconds) {
        stroke.setAlpha((int)(255 * Math.min(1, Math.max(0, seconds / INTRO))));
        canvas.save();
        canvas.translate(x, y);
        canvas.scale(unit, unit);
        canvas.drawPath(wave, stroke);
        canvas.restore();
    }
}
