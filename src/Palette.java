package io.github.krotname.splittimezone;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;

/** Design tokens aligned with NetMode (calm dark/light) and ADB SSH Tunnel (tactile accents). */
final class Palette {
    final boolean dark;
    final int bg, surface, surface2, line, ink, muted, header;
    final int ctaBg, ctaInk, navBar, navPill;

    // Semantic icon bubbles & tiles: strong foreground + soft background
    final int teal, tealBg;
    final int blue, blueBg;
    final int violet, violetBg;
    final int amber, amberBg;
    final int rose, roseBg;
    final int gray, grayBg;

    // Hero power gradients (start -> end) and headline tint
    final int activeStart, activeEnd, activeInk;
    final int idleStart, idleEnd, idleInk;
    final int workStart, workEnd, workInk;
    final int pauseStart, pauseEnd, pauseInk;
    final int attnStart, attnEnd, attnInk;
    final int offStart, offEnd, offInk;
    final int onPower;

    Palette(boolean dark) {
        this.dark = dark;
        onPower = 0xFFFFFFFF;
        if (dark) {
            bg       = 0xFF0F1115;
            surface  = 0xFF181B21;
            surface2 = 0xFF20242B;
            line     = 0xFF262A31;
            ink      = 0xFFECEBE6;
            muted    = 0xFF9A9993;
            header   = 0xFFFFFFFF;
            ctaBg    = 0xFFECEBE6;
            ctaInk   = 0xFF0F1115;
            navBar   = 0xFF13161B;
            navPill  = 0xFF262A31;

            teal     = 0xFF9FE1CB; tealBg   = 0xFF085041;
            blue     = 0xFF93C5FD; blueBg   = 0xFF172554;
            violet   = 0xFFC4B5FD; violetBg = 0xFF2E1065;
            amber    = 0xFFFAC775; amberBg  = 0xFF633806;
            rose     = 0xFFFB7185; roseBg   = 0xFF4C0519;
            gray     = 0xFFD3D1C7; grayBg   = 0xFF2C313A;

            activeStart = 0xFF34D399; activeEnd = 0xFF059669; activeInk = 0xFF34D399;
            idleStart   = 0xFF2DD4BF; idleEnd   = 0xFF0F766E; idleInk   = 0xFF5EEAD4;
            workStart   = 0xFFFBBF24; workEnd   = 0xFFD97706; workInk   = 0xFFFBBF24;
            pauseStart  = 0xFF60A5FA; pauseEnd  = 0xFF2563EB; pauseInk  = 0xFF93C5FD;
            attnStart   = 0xFFFB7185; attnEnd   = 0xFFE11D48; attnInk   = 0xFFFB7185;
            offStart    = 0xFF475569; offEnd    = 0xFF334155; offInk    = 0xFFD1D5DB;
        } else {
            bg       = 0xFFF4F5F7;
            surface  = 0xFFFFFFFF;
            surface2 = 0xFFEEF0F3;
            line     = 0xFFE2E4E8;
            ink      = 0xFF15171B;
            muted    = 0xFF6A6D74;
            header   = 0xFF15171B;
            ctaBg    = 0xFF15171B;
            ctaInk   = 0xFFFFFFFF;
            navBar   = 0xFFFFFFFF;
            navPill  = 0xFFE6E8EC;

            teal     = 0xFF0F6E56; tealBg   = 0xFFE1F5EE;
            blue     = 0xFF2563EB; blueBg   = 0xFFE0ECFF;
            violet   = 0xFF7C3AED; violetBg = 0xFFEDE9FE;
            amber    = 0xFF9A5B0A; amberBg  = 0xFFFAEEDA;
            rose     = 0xFFBE123C; roseBg   = 0xFFFFE4E6;
            gray     = 0xFF5F5E5A; grayBg   = 0xFFEAECEF;

            activeStart = 0xFF34D399; activeEnd = 0xFF059669; activeInk = 0xFF047857;
            idleStart   = 0xFF2DD4BF; idleEnd   = 0xFF0D9488; idleInk   = 0xFF0F766E;
            workStart   = 0xFFFBBF24; workEnd   = 0xFFD97706; workInk   = 0xFFB45309;
            pauseStart  = 0xFF60A5FA; pauseEnd  = 0xFF2563EB; pauseInk  = 0xFF1D4ED8;
            attnStart   = 0xFFFB7185; attnEnd   = 0xFFE11D48; attnInk   = 0xFFBE123C;
            offStart    = 0xFFCBD5E1; offEnd    = 0xFF94A3B8; offInk    = 0xFF374151;
        }
    }

    int[] toneColors(UiState.Tone tone) {
        switch (tone) {
            case ACTIVE:    return new int[]{activeStart, activeEnd, activeInk};
            case IDLE_HOME: return new int[]{idleStart, idleEnd, idleInk};
            case WORKING:   return new int[]{workStart, workEnd, workInk};
            case PAUSED:    return new int[]{pauseStart, pauseEnd, pauseInk};
            case ATTENTION: return new int[]{attnStart, attnEnd, attnInk};
            default:        return new int[]{offStart, offEnd, offInk};
        }
    }

    static int fade(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    static GradientDrawable rounded(int fill, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        return d;
    }

    static GradientDrawable bordered(int fill, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable d = rounded(fill, radiusPx);
        if (strokePx > 0) d.setStroke(strokePx, strokeColor);
        return d;
    }

    static GradientDrawable circle(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        return d;
    }

    RippleDrawable ripple(int fill, int strokeColor, int strokePx, float radiusPx) {
        int press = fade(dark ? Color.WHITE : Color.BLACK, dark ? 0x22 : 0x16);
        GradientDrawable content = bordered(fill, strokeColor, strokePx, radiusPx);
        GradientDrawable mask = rounded(Color.WHITE, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(press), content, mask);
    }

    RippleDrawable borderlessRipple(float radiusPx) {
        int press = fade(dark ? Color.WHITE : Color.BLACK, dark ? 0x24 : 0x18);
        GradientDrawable mask = rounded(Color.WHITE, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(press), null, mask);
    }
}
