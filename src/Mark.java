package io.github.krotname.splittimezone;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Crisp monochrome icons drawn on a 24 dp grid. Host supplies accessibility labels. */
final class Mark extends Drawable {
    static final int HOME = 0, GLOBE = 1, LINK = 2, SETTINGS = 3, REFRESH = 4, INFO = 5,
            BACK = 6, NEXT = 7, PHONE = 8, START = 9, STOP = 10, SEARCH = 11, PREVIEW = 12,
            SUN = 13, LANGUAGE = 14, EXTERNAL = 15, WIFI = 16, CHECK = 17,
            POWER = 18, SHIELD = 19, WARNING = 20, BELL = 21, COPY = 22, ACTIVITY = 23,
            RULES = 24, TERMINAL = 25, CLOCK = 26;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int symbol, size;

    Mark(int symbol, int color, int pixels) {
        this(symbol, color, pixels, 1.9f);
    }

    Mark(int symbol, int color, int pixels, float strokeWidth) {
        this.symbol = symbol;
        this.size = pixels;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(strokeWidth);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(color);
        fill.setStyle(Paint.Style.FILL);
        fill.setColor(color);
    }

    private void line(Canvas c, float... pts) {
        Path path = new Path();
        path.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) path.lineTo(pts[i], pts[i + 1]);
        c.drawPath(path, p);
    }

    @Override public void draw(Canvas c) {
        Rect r = getBounds();
        if (r.width() <= 0 || r.height() <= 0) return;
        c.save();
        c.translate(r.left, r.top);
        c.scale(r.width() / 24f, r.height() / 24f);
        switch (symbol) {
            case HOME:
                line(c, 3, 10.5f, 12, 3.5f, 21, 10.5f);
                line(c, 5.5f, 9.5f, 5.5f, 20, 10, 20, 10, 14.5f, 14, 14.5f, 14, 20, 18.5f, 20, 18.5f, 9.5f);
                break;
            case GLOBE:
                c.drawCircle(12, 12, 8.8f, p);
                c.drawOval(8.2f, 3.2f, 15.8f, 20.8f, p);
                line(c, 3.4f, 12, 20.6f, 12);
                break;
            case LINK:
                c.rotate(-45, 12, 12);
                c.drawArc(2, 8.2f, 11, 15.8f, 55, 250, false, p);
                c.drawArc(13, 8.2f, 22, 15.8f, 235, 250, false, p);
                line(c, 7.5f, 12, 16.5f, 12);
                break;
            case SETTINGS:
                for (int i = 0; i < 3; i++) {
                    float y = 5.5f + i * 6.5f;
                    float x = i == 1 ? 15.5f : 8.5f;
                    line(c, 3.5f, y, x - 2.3f, y);
                    line(c, x + 2.3f, y, 20.5f, y);
                    c.drawCircle(x, y, 2.3f, p);
                }
                break;
            case REFRESH:
                c.drawArc(4.2f, 4.2f, 19.8f, 19.8f, -45, 285, false, p);
                line(c, 15.8f, 4.5f, 19.8f, 4.5f, 19.8f, 8.5f);
                break;
            case INFO:
                c.drawCircle(12, 12, 8.8f, p);
                line(c, 12, 11.2f, 12, 16.2f);
                c.drawCircle(12, 7.8f, 1.05f, fill);
                break;
            case BACK:
                line(c, 15, 5.5f, 8.5f, 12, 15, 18.5f);
                break;
            case NEXT:
                line(c, 9.5f, 5.5f, 16, 12, 9.5f, 18.5f);
                break;
            case PHONE:
                c.drawRoundRect(6.5f, 2.5f, 17.5f, 21.5f, 2.8f, 2.8f, p);
                line(c, 10.5f, 18.2f, 13.5f, 18.2f);
                break;
            case START:
                line(c, 7, 5, 19, 12, 7, 19, 7, 5);
                break;
            case STOP:
                c.drawRoundRect(5.5f, 5.5f, 18.5f, 18.5f, 2.5f, 2.5f, p);
                break;
            case SEARCH:
                c.drawCircle(10.5f, 10.5f, 6.5f, p);
                line(c, 15.3f, 15.3f, 20.5f, 20.5f);
                break;
            case PREVIEW:
                line(c, 8, 6.5f, 3, 12, 8, 17.5f);
                line(c, 16, 6.5f, 21, 12, 16, 17.5f);
                line(c, 13.8f, 4.5f, 10.2f, 19.5f);
                break;
            case SUN:
                c.drawCircle(12, 12, 4.2f, p);
                for (int i = 0; i < 8; i++) {
                    line(c, 12, 2.5f, 12, 4.5f);
                    c.rotate(45, 12, 12);
                }
                break;
            case LANGUAGE:
                line(c, 3.5f, 6.5f, 14.5f, 6.5f);
                line(c, 9, 3.5f, 9, 6.5f);
                line(c, 5.5f, 9.5f, 11, 15.5f);
                line(c, 12.5f, 6.5f, 9.8f, 12, 4.5f, 16.5f);
                line(c, 12.5f, 20.5f, 17, 10.5f, 21.5f, 20.5f);
                line(c, 14.2f, 17.2f, 19.8f, 17.2f);
                break;
            case EXTERNAL:
                line(c, 14, 3.5f, 20.5f, 3.5f, 20.5f, 10);
                line(c, 20.5f, 3.5f, 10.5f, 13.5f);
                line(c, 10.5f, 5.5f, 4.5f, 5.5f, 4.5f, 19.5f, 18.5f, 19.5f, 18.5f, 13.5f);
                break;
            case WIFI:
                for (int i = 0; i < 3; i++) {
                    float d = 4.6f + i * 3.8f;
                    c.drawArc(12 - d, 19.2f - d, 12 + d, 19.2f + d, -132, 84, false, p);
                }
                c.drawCircle(12, 18.8f, 1.35f, fill);
                break;
            case CHECK:
                line(c, 4.5f, 12.5f, 9.5f, 17.5f, 20, 6.5f);
                break;
            case POWER:
                c.drawArc(4.8f, 4.8f, 19.2f, 19.2f, -55, 290, false, p);
                line(c, 12, 3.2f, 12, 11.5f);
                break;
            case SHIELD:
                line(c, 12, 3, 19.5f, 6, 19.5f, 11.5f, 18.5f, 15.5f, 15.5f, 18.8f, 12, 21,
                        8.5f, 18.8f, 5.5f, 15.5f, 4.5f, 11.5f, 4.5f, 6, 12, 3);
                line(c, 9, 12.2f, 11.2f, 14.4f, 15.5f, 9.8f);
                break;
            case WARNING:
                line(c, 12, 3.5f, 21, 19.5f, 3, 19.5f, 12, 3.5f);
                line(c, 12, 9.5f, 12, 13.8f);
                c.drawCircle(12, 16.6f, 1.05f, fill);
                break;
            case BELL:
                c.drawArc(6.5f, 4, 17.5f, 15, 180, 180, false, p);
                line(c, 6.5f, 9.5f, 6.5f, 14.5f, 4.5f, 17, 19.5f, 17, 17.5f, 14.5f, 17.5f, 9.5f);
                c.drawArc(9.8f, 17.2f, 14.2f, 21, 0, 180, false, p);
                break;
            case COPY:
                c.drawRoundRect(8.5f, 8.5f, 20, 20, 2.2f, 2.2f, p);
                line(c, 15.5f, 8.5f, 15.5f, 5, 14.5f, 4, 5, 4, 4, 5, 4, 14.5f, 5, 15.5f, 8.5f, 15.5f);
                break;
            case ACTIVITY:
                line(c, 2.5f, 12, 6.5f, 12, 9.5f, 5, 14.5f, 19, 17.5f, 12, 21.5f, 12);
                break;
            case RULES:
                line(c, 8.5f, 6.5f, 20, 6.5f);
                line(c, 8.5f, 12, 20, 12);
                line(c, 8.5f, 17.5f, 20, 17.5f);
                c.drawCircle(4.8f, 6.5f, 1.2f, fill);
                c.drawCircle(4.8f, 12, 1.2f, fill);
                c.drawCircle(4.8f, 17.5f, 1.2f, fill);
                break;
            case TERMINAL:
                c.drawRoundRect(3, 4.5f, 21, 19.5f, 2.8f, 2.8f, p);
                line(c, 7.2f, 9.5f, 10.5f, 12, 7.2f, 14.5f);
                line(c, 12.5f, 14.8f, 16.8f, 14.8f);
                break;
            case CLOCK:
                c.drawCircle(12, 12, 8.8f, p);
                line(c, 12, 7, 12, 12.2f, 15.5f, 14.2f);
                break;
        }
        c.restore();
    }

    @Override public int getIntrinsicWidth() { return size; }
    @Override public int getIntrinsicHeight() { return size; }
    @Override public void setAlpha(int alpha) { p.setAlpha(alpha); fill.setAlpha(alpha); invalidateSelf(); }
    @Override public void setColorFilter(ColorFilter filter) { p.setColorFilter(filter); fill.setColorFilter(filter); invalidateSelf(); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
