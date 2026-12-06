package com.corejbh.cleanswap;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;

/**
 * The launch screen: the TransAct arrows on their own tile under a mint glow, the
 * name, and one line saying what the app does - then it is gone.
 *
 * The screen exists so the app does not open on a bare dark rectangle while the
 * WebView is prepared and the single page is parsed. It draws over the WebView
 * rather than in front of it in the launch order, so nothing about the swap
 * screen waits for it: the page loads underneath the whole time and the splash
 * only fades away from in front of it.
 *
 * One animator drives the whole beat. It is drawn, not composed from widget
 * animations, because the glow, the tile and the tracked-out name have to arrive
 * together as one picture: an alpha ramp in, a held beat, an alpha ramp out, and
 * a small settle of the mark so the arrival reads as the app coming up.
 */
final class SplashView extends View {

    /** Called once, when the splash has faded out and the view takes itself off the window. */
    interface OnFinished {
        void onSplashFinished();
    }

    /* 1020 ms: 316 ms in, 357 ms held, 347 ms out. Short enough that it never
       delays a swap, long enough that the eye reads a face rather than a flash. */
    private static final long TOTAL_MS = 1020L;
    private static final float IN_END = 0.31f;
    private static final float HOLD_END = 0.66f;

    private static final int BACKGROUND_TOP = 0xFF0A1A15;
    private static final int BACKGROUND_BOTTOM = 0xFF050B09;
    /* The field the arrow artwork was drawn on, so the tile and the mark inside
       it never show a seam. */
    private static final int TILE = 0xFF07090C;
    private static final int MINT = 0xFF10B981;
    private static final int MINT_LIGHT = 0xFFA7F3D0;
    private static final int MINT_DIM = 0xFF6EE7B7;

    private final Paint backgroundPaint = new Paint();
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tilePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF tileRect = new RectF();
    private final RectF iconRect = new RectF();
    private final Paint.FontMetrics titleMetrics = new Paint.FontMetrics();
    private final Paint.FontMetrics subtitleMetrics = new Paint.FontMetrics();
    private final Bitmap icon;
    private final String title;
    private final String subtitle;
    private final float density;
    private final float scaledDensity;
    private final Interpolator easeOut = new DecelerateInterpolator();
    private final Interpolator easeIn = new AccelerateInterpolator();

    /* Everything about the picture that depends on the size, worked out once in
       onSizeChanged: onDraw runs every frame of the beat and allocates nothing. */
    private LinearGradient backgroundShader;
    private RadialGradient glowShader;
    private float glowRadius;
    private float titleBaseline;
    private float subtitleBaseline;
    private float titleSize;
    private float tracking;
    private float subtitleSize;
    private float subtitleTracking;

    private OnFinished listener;
    private ValueAnimator animator;
    private float progress = 1f;

    /** The constructor layout tools look for; the splash itself is created by the activity. */
    SplashView(Context context) {
        this(context, null);
    }

    SplashView(Context context, OnFinished listener) {
        super(context);
        this.listener = listener;
        this.density = getResources().getDisplayMetrics().density;
        this.scaledDensity = getResources().getDisplayMetrics().scaledDensity;
        this.title = getResources().getString(R.string.splash_title);
        this.subtitle = getResources().getString(R.string.splash_subtitle);
        this.icon = BitmapFactory.decodeResource(getResources(), R.drawable.ic_launcher_foreground);

        // A face, not an ornament: nothing here is read out or focused.
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);

        titlePaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        subtitlePaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.2f));
        borderPaint.setColor(MINT);
    }

    /** Starts the beat. Safe to call once; a second call is ignored. */
    void start() {
        if (animator != null) {
            return;
        }
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(TOTAL_MS);
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                progress = (float) animation.getAnimatedValue();
                invalidate();
            }
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator animation) {
                finish();
            }
        });
        animator.start();
    }

    /** Stops the beat without calling back: the screen is going away. */
    void stop() {
        listener = null;
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    private void finish() {
        animator = null;
        ViewParent parent = getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(this);
        }
        OnFinished callback = listener;
        listener = null;
        if (callback != null) {
            callback.onSplashFinished();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        layoutScene(w, h);
    }

    /**
     * Places the mark, the name and the line as one block in the middle of the
     * screen, and builds the two gradients that carry the light.
     */
    private void layoutScene(float w, float h) {
        if (w <= 0f || h <= 0f) {
            return;
        }
        backgroundShader = new LinearGradient(0f, 0f, 0f, h,
                BACKGROUND_TOP, BACKGROUND_BOTTOM, Shader.TileMode.CLAMP);
        backgroundPaint.setShader(backgroundShader);

        float tile = Math.min(dp(122f), Math.min(w, h) * 0.36f);
        titleSize = sp(29f);
        tracking = sp(9.5f);
        subtitleSize = sp(11f);
        subtitleTracking = sp(1.2f);
        float maxLine = w - dp(40f);
        // A narrow screen narrows the face and its tracking together, so the line
        // shrinks as one picture instead of spacing out into the edges.
        float titleScale = fit(titlePaint, title, tracking, titleSize, maxLine);
        float subtitleScale = fit(subtitlePaint, subtitle, subtitleTracking, subtitleSize, maxLine);
        titleSize *= titleScale;
        tracking *= titleScale;
        subtitleSize *= subtitleScale;
        subtitleTracking *= subtitleScale;

        titlePaint.setTextSize(titleSize);
        titlePaint.getFontMetrics(titleMetrics);
        subtitlePaint.setTextSize(subtitleSize);
        subtitlePaint.getFontMetrics(subtitleMetrics);

        float cx = w / 2f;
        float gapTileTitle = dp(42f);
        float gapTitleSubtitle = dp(13f);
        float titleHeight = titleMetrics.descent - titleMetrics.ascent;
        float subtitleHeight = subtitleMetrics.descent - subtitleMetrics.ascent;
        float block = tile + gapTileTitle + titleHeight + gapTitleSubtitle + subtitleHeight;
        float top = (h - block) / 2f;

        tileRect.set(cx - tile / 2f, top, cx + tile / 2f, top + tile);
        titleBaseline = tileRect.bottom + gapTileTitle - titleMetrics.ascent;
        subtitleBaseline = titleBaseline + titleMetrics.descent + gapTitleSubtitle
                - subtitleMetrics.ascent;

        float tileCx = tileRect.centerX();
        float tileCy = tileRect.centerY();
        glowRadius = tile * 1.95f;
        glowShader = new RadialGradient(tileCx, tileCy, glowRadius,
                new int[]{withAlpha(MINT, 0.30f), withAlpha(MINT, 0.10f), withAlpha(MINT, 0f)},
                new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);

        /* The artwork is the adaptive-icon foreground: the arrows sit in the
           middle 72 of its 108 unit canvas, so it is drawn slightly wider than
           the tile to put the arrows at roughly two thirds of it. */
        float iconSize = tile * 1.14f;
        iconRect.set(tileCx - iconSize / 2f, tileCy - iconSize / 2f,
                tileCx + iconSize / 2f, tileCy + iconSize / 2f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (backgroundShader == null || glowShader == null) {
            return;
        }
        float appear = appearAt(progress);
        /* The field the splash is drawn on has to fade with the picture, or the
           last frame would cut to the page instead of dissolving into it. It
           stays solid while the mark arrives (the page behind is still a blank
           WebView), and leaves with everything else. */
        backgroundPaint.setAlpha((int) (255f * veilAt(progress)));
        canvas.drawRect(0f, 0f, getWidth(), getHeight(), backgroundPaint);

        float tileCx = tileRect.centerX();
        float tileCy = tileRect.centerY();

        // The glow sits under the mark, wide enough to be felt rather than seen.
        glowPaint.setShader(glowShader);
        glowPaint.setAlpha((int) (255f * appear));
        canvas.drawCircle(tileCx, tileCy, glowRadius, glowPaint);

        // The mark settles from 94% as it arrives; the glow above is drawn before
        // it so the tile stays crisp.
        canvas.save();
        float scale = 0.94f + 0.06f * appear;
        canvas.scale(scale, scale, tileCx, tileCy);
        tilePaint.setColor(withAlpha(TILE, appear));
        float radius = tileRect.width() * 0.26f;
        canvas.drawRoundRect(tileRect, radius, radius, tilePaint);
        borderPaint.setColor(withAlpha(MINT, 0.35f * appear));
        canvas.drawRoundRect(tileRect, radius, radius, borderPaint);
        if (icon != null) {
            iconPaint.setAlpha((int) (255f * appear));
            canvas.drawBitmap(icon, null, iconRect, iconPaint);
        }
        canvas.restore();

        drawTracked(canvas, title, titlePaint, tracking, titleSize, tileCx, titleBaseline,
                withAlpha(MINT_LIGHT, appear));
        drawTracked(canvas, subtitle, subtitlePaint, subtitleTracking, subtitleSize, tileCx,
                subtitleBaseline, withAlpha(MINT_DIM, 0.72f * appear));
    }

    /** Alpha multiplier for the drawn content at a point in the beat. */
    private float appearAt(float p) {
        if (p < IN_END) {
            return easeOut.getInterpolation(p / IN_END);
        }
        if (p < HOLD_END) {
            return 1f;
        }
        return outAt(p);
    }

    /** Alpha of the field itself: solid until the mark has arrived, then out with it. */
    private float veilAt(float p) {
        return p < HOLD_END ? 1f : outAt(p);
    }

    private float outAt(float p) {
        return 1f - easeIn.getInterpolation((p - HOLD_END) / (1f - HOLD_END));
    }

    /**
     * Draws text one character at a time, so the spacing between letters is part
     * of the mark. {@code Paint} has no letter spacing of its own, and a row of
     * {@code TextViews} would be three views to keep in step with one fade.
     */
    private void drawTracked(Canvas canvas, String text, Paint paint, float spacing,
                             float size, float cx, float baseline, int color) {
        if (text.isEmpty()) {
            return;
        }
        paint.setTextSize(size);
        paint.setColor(color);
        float x = cx - trackedWidth(paint, text, spacing) / 2f;
        for (int i = 0; i < text.length(); i++) {
            canvas.drawText(text, i, i + 1, x, baseline, paint);
            x += paint.measureText(text, i, i + 1) + spacing;
        }
    }

    private static float trackedWidth(Paint paint, String text, float spacing) {
        float width = 0f;
        for (int i = 0; i < text.length(); i++) {
            width += paint.measureText(text, i, i + 1);
        }
        return width + spacing * Math.max(0, text.length() - 1);
    }

    /**
     * Finds the largest fraction of {@code size} at which the tracked line fits,
     * and leaves the paint at that size. Returns the factor to apply to the size
     * and the tracking alike.
     */
    private static float fit(Paint paint, String text, float spacing, float size, float maxWidth) {
        float factor = 1f;
        paint.setTextSize(size);
        while (factor > 0.25f && trackedWidth(paint, text, spacing * factor) > maxWidth) {
            factor *= 0.94f;
            paint.setTextSize(size * factor);
        }
        return factor;
    }

    private static int withAlpha(int color, float alpha) {
        int a = Math.round(255f * Math.max(0f, Math.min(1f, alpha)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private float dp(float value) {
        return value * density;
    }

    private float sp(float value) {
        return value * scaledDensity;
    }
}
