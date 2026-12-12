package com.aicodix.rattlegram;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

public class OrfeuszPatternView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable mark;
    public OrfeuszPatternView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mark = context.getDrawable(R.drawable.orfeusz_exact);
        paint.setColor(0x1469F02E);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(getResources().getDisplayMetrics().density);
        setWillNotDraw(false);
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float density = getResources().getDisplayMetrics().density;
        float w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0 || mark == null) return;
        int cols = Math.max(3, (int)(w / (74 * density)));
        int rows = Math.max(4, (int)(h / (78 * density)));
        float cellW = w / cols, cellH = h / rows;
        int save = canvas.save();
        for (int row = 0; row < rows; row++) {
            for (int col = 0; col < cols; col++) {
                int seed = row * 37 + col * 19 + 11;
                float cx = (col + 0.5f) * cellW + ((seed * 13) % 17 - 8) * density;
                float cy = (row + 0.5f) * cellH + ((seed * 7) % 15 - 7) * density;
                float radius = (15 + seed % 8) * density;
                canvas.drawCircle(cx, cy, radius, paint);
                int size = (int)(radius * 1.35f);
                mark.setBounds((int)cx-size/2, (int)cy-size/2, (int)cx+size/2, (int)cy+size/2);
                mark.setAlpha(23 + seed % 12);
                int iconSave = canvas.save();
                float tilt = -18f - (seed % 13);
                canvas.rotate(tilt, cx, cy);
                mark.draw(canvas);
                canvas.restoreToCount(iconSave);
            }
        }
        mark.setAlpha(255);
        canvas.restoreToCount(save);
    }
}