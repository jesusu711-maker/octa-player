package com.sebas.reproductor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.RecoverableSecurityException;
import android.content.IntentSender;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.AudioAttributes;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Size;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 2001;
    private static final int REQ_DELETE = 2003;      // Android 11+: createDeleteRequest
    private static final int REQ_DELETE_29 = 2004;   // Android 10: RecoverableSecurityException
    private static final int REQ_WRITE_DELETE = 2005; // Android 8-9: WRITE_EXTERNAL_STORAGE

    // ---------- Temas ----------
    static class Theme {
        final String name; final int bg, surface, surface2, accent, text, sub;
        Theme(String n, String bg, String s, String s2, String a, String t, String sub) {
            name = n; this.bg = Color.parseColor(bg); surface = Color.parseColor(s);
            surface2 = Color.parseColor(s2); accent = Color.parseColor(a);
            text = Color.parseColor(t); this.sub = Color.parseColor(sub);
        }
    }
    static final Theme[] THEMES = {
        new Theme("Octa oscuro menta", "#0B0F14", "#151C24", "#1E2933", "#2EE6A8", "#F2F5F7", "#9FB0BC"),
        new Theme("Azul noche", "#070D1F", "#101A33", "#1A2947", "#4DA3FF", "#EDF3FF", "#93A7C9"),
        new Theme("Violeta", "#150A24", "#221238", "#301A4D", "#B07CFF", "#F4EEFF", "#B3A1D1"),
        new Theme("Rojo vinilo", "#1A0B0B", "#2A1212", "#3A1A1A", "#FF5252", "#FFF0F0", "#C9A1A1"),
        new Theme("Claro", "#F4F6F8", "#FFFFFF", "#E4EAF0", "#00875F", "#14202B", "#5B6B7A"),
    };
    private int themeIndex = 0;
    private Theme T() { return THEMES[Math.max(0, Math.min(themeIndex, THEMES.length - 1))]; }

    // ---------- Modelo ----------
    static class Track {
        long id; Uri uri; String title = "", artist = "", album = "", fileName = "", bucket = "";
        long durationMs = -1; long dateAdded = 0; boolean isVideo;
        Track(long id, Uri uri, boolean isVideo) { this.id = id; this.uri = uri; this.isVideo = isVideo; }
        String key() { return uri == null ? "" : uri.toString(); }
        String artistOrUnknown() {
            return (artist == null || artist.isEmpty() || "<unknown>".equals(artist)) ? "Desconocido" : artist;
        }
        String displaySub() {
            StringBuilder sb = new StringBuilder(artistOrUnknown());
            if (album != null && !album.isEmpty() && !"<unknown>".equals(album)) sb.append("  •  ").append(album);
            if (durationMs > 0) sb.append("  •  ").append(fmtTime(durationMs));
            return sb.toString();
        }
    }
    static class Group {
        String name; final List<Track> tracks = new ArrayList<>();
        Group(String n) { name = n; }
    }
    static class Playlist {
        String name; final List<String> uris = new ArrayList<>();
        Playlist(String n) { name = n; }
    }

    /** Vinilo detallado que gira, con brazo de tocadiscos metálico. */
    class VinylView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap artwork; private float angle = 0f; private boolean spinning = false;
        private float armT = 0f; // 0 reposo, 1 sobre el disco
        VinylView(android.content.Context ctx) { super(ctx); setFocusable(false); }
        void setArtwork(Bitmap b) { artwork = b; invalidate(); }
        void setSpinning(boolean on) {
            if (spinning == on) return;
            spinning = on; postInvalidate();
        }
        private int metal(float f) { // gris metálico según luz 0..1
            int v = (int) (90 + 150 * Math.max(0f, Math.min(1f, f)));
            return Color.rgb(v, v + 4, v + 10);
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            float cx = w * 0.475f, cy = h * 0.545f;
            float r = Math.min(w, h) * 0.425f;
            if (r <= 10) return;
            boolean light = themeIndex == THEMES.length - 1;

            // Sombra suave bajo el disco
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(light ? 55 : 130, 0, 0, 0));
            canvas.drawOval(new RectF(cx - r * 0.96f, cy + r * 0.80f, cx + r * 0.96f, cy + r * 1.04f), paint);

            canvas.save();
            canvas.rotate(angle, cx, cy);
            // Cuerpo del vinilo con degradado radial (centro apenas más claro)
            paint.setShader(new RadialGradient(cx, cy, r,
                    new int[]{Color.parseColor("#232329"), Color.parseColor("#101013"),
                              Color.parseColor("#08080A")},
                    new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
            // Surcos concéntricos con variación (bandas de canciones)
            paint.setStyle(Paint.Style.STROKE);
            float gr = r * 0.965f;
            int band = 0;
            while (gr > r * 0.635f) {
                float bandW = r * (0.028f + 0.014f * ((band * 37) % 3));
                for (float g2 = gr; g2 > gr - bandW && g2 > r * 0.635f; g2 -= Math.max(2.2f, r * 0.006f)) {
                    int a = 16 + (int) (26 * Math.abs(Math.sin(g2 * 0.55f)));
                    paint.setColor(Color.argb(a, 255, 255, 255));
                    paint.setStrokeWidth(1.1f);
                    canvas.drawCircle(cx, cy, g2, paint);
                }
                gr -= bandW + r * 0.012f; // separación entre bandas
                paint.setColor(Color.argb(52, 255, 255, 255));
                paint.setStrokeWidth(1.6f);
                canvas.drawCircle(cx, cy, gr + r * 0.006f, paint);
                band++;
            }
            canvas.restore();

            // Brillo diagonal fijo (luz), recortado al disco, no gira con él
            canvas.save();
            Path discClip = new Path();
            discClip.addCircle(cx, cy, r, Path.Direction.CW);
            canvas.clipPath(discClip);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(cx - r, cy - r, cx + r * 0.55f, cy + r * 0.55f,
                    new int[]{Color.argb(0, 255, 255, 255), Color.argb(38, 255, 255, 255),
                              Color.argb(0, 255, 255, 255), Color.argb(20, 255, 255, 255),
                              Color.argb(0, 255, 255, 255)},
                    new float[]{0f, 0.34f, 0.52f, 0.78f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(cx - r, cy - r, cx + r, cy + r, paint);
            paint.setShader(null);
            canvas.restore();

            // Borde exterior con luz
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.parseColor("#4A5058"));
            paint.setStrokeWidth(Math.max(2f, r * 0.008f));
            canvas.drawCircle(cx, cy, r - 1f, paint);
            paint.setColor(Color.argb(120, 255, 255, 255));
            paint.setStrokeWidth(Math.max(1.4f, r * 0.005f));
            canvas.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), 195, 95, false, paint);

            // Etiqueta central grande con carátula (gira con el disco)
            float lr = r * 0.615f;
            canvas.save();
            canvas.rotate(angle, cx, cy);
            if (artwork != null && !artwork.isRecycled()) {
                canvas.save();
                Path clip = new Path();
                clip.addCircle(cx, cy, lr, Path.Direction.CW);
                canvas.clipPath(clip);
                float scale = Math.max((lr * 2) / artwork.getWidth(), (lr * 2) / artwork.getHeight());
                float bw = artwork.getWidth() * scale, bh = artwork.getHeight() * scale;
                paint.setStyle(Paint.Style.FILL);
                canvas.drawBitmap(artwork, null,
                        new RectF(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f), paint);
                // leve oscurecido inferior para dar volumen
                paint.setShader(new LinearGradient(cx, cy - lr, cx, cy + lr,
                        new int[]{Color.argb(0, 0, 0, 0), Color.argb(46, 0, 0, 0)},
                        null, Shader.TileMode.CLAMP));
                canvas.drawRect(cx - lr, cy - lr, cx + lr, cy + lr, paint);
                paint.setShader(null);
                canvas.restore();
            } else {
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new RadialGradient(cx - lr * 0.3f, cy - lr * 0.3f, lr * 1.5f,
                        new int[]{T().surface2, T().surface}, null, Shader.TileMode.CLAMP));
                canvas.drawCircle(cx, cy, lr, paint);
                paint.setShader(null);
                Path star = new Path();
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI / 8 * i - Math.PI / 2;
                    float rad = (i % 2 == 0) ? lr * 0.82f : lr * 0.46f;
                    float x = cx + (float) (Math.cos(a) * rad), y = cy + (float) (Math.sin(a) * rad);
                    if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
                }
                star.close();
                paint.setColor(T().accent);
                canvas.drawPath(star, paint);
            }
            canvas.restore();
            // Anillo de la etiqueta + eje metálico
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.argb(105, 255, 255, 255));
            paint.setStrokeWidth(1.8f);
            canvas.drawCircle(cx, cy, lr, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cx - r * 0.012f, cy - r * 0.012f, r * 0.045f,
                    new int[]{metal(0.95f), metal(0.35f)}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r * 0.038f, paint);
            paint.setShader(null);
            paint.setColor(Color.parseColor("#14161A"));
            canvas.drawCircle(cx, cy, r * 0.016f, paint);

            drawTonearm(canvas, w, h, cx, cy, r);

            float target = spinning ? 1f : 0f;
            if (spinning || Math.abs(armT - target) > 0.001f) {
                if (spinning) angle = (angle + 0.55f) % 360f;
                armT += (target - armT) * 0.055f; // easing suave
                if (Math.abs(armT - target) <= 0.001f) armT = target;
                postInvalidateDelayed(16);
            }
        }
        private void drawTonearm(Canvas canvas, float w, float h, float cx, float cy, float r) {
            float px = w * 0.855f, py = h * 0.115f; // pivote arriba a la derecha
            // Aguja: reposo fuera del disco / sobre los surcos al reproducir
            float restX = cx + r * 1.06f, restY = cy - r * 0.62f;
            float playX = cx + r * 0.60f, playY = cy - r * 0.70f;
            float e = armT * armT * (3 - 2 * armT); // smoothstep
            float nx = restX + (playX - restX) * e;
            float ny = restY + (playY - restY) * e;
            // Punto de control para la curva del tubo
            float mx = (px + nx) / 2f + r * 0.10f, my = (py + ny) / 2f - r * 0.05f;

            // Contrapeso (stub opuesto al tubo)
            double dirA = Math.atan2(ny - py, nx - px);
            float cwX = px - (float) Math.cos(dirA) * r * 0.17f;
            float cwY = py - (float) Math.sin(dirA) * r * 0.17f;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(metal(0.45f));
            paint.setStrokeWidth(r * 0.045f);
            canvas.drawLine(px, py, cwX, cwY, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new RadialGradient(cwX - r * 0.02f, cwY - r * 0.02f, r * 0.085f,
                    new int[]{metal(0.9f), metal(0.25f)}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(cwX, cwY, r * 0.072f, paint);
            paint.setShader(null);

            // Tubo curvo: sombra, cuerpo metálico y brillo
            Path tube = new Path();
            tube.moveTo(px, py);
            tube.quadTo(mx, my, nx, ny);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.argb(90, 0, 0, 0));
            paint.setStrokeWidth(r * 0.040f);
            canvas.save(); canvas.translate(r * 0.012f, r * 0.02f);
            canvas.drawPath(tube, paint); canvas.restore();
            paint.setColor(metal(0.72f));
            paint.setStrokeWidth(r * 0.034f);
            canvas.drawPath(tube, paint);
            paint.setColor(metal(1f));
            paint.setStrokeWidth(r * 0.012f);
            canvas.save(); canvas.translate(-r * 0.006f, -r * 0.008f);
            canvas.drawPath(tube, paint); canvas.restore();

            // Cabezal (headshell) angulado + cartucho + aguja
            canvas.save();
            canvas.translate(nx, ny);
            canvas.rotate((float) Math.toDegrees(dirA) + 24f);
            float hw = r * 0.052f, hh = r * 0.16f;
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(-hw, 0, hw, 0,
                    new int[]{metal(0.95f), metal(0.45f), metal(0.8f)}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(-hw, -hh * 0.55f, hw, hh * 0.45f), hw * 0.7f, hw * 0.7f, paint);
            paint.setShader(null);
            paint.setColor(Color.parseColor("#1B1E24"));
            canvas.drawRoundRect(new RectF(-hw * 0.72f, hh * 0.30f, hw * 0.72f, hh * 0.62f),
                    hw * 0.4f, hw * 0.4f, paint);
            paint.setColor(T().accent);
            canvas.drawCircle(0, hh * 0.66f, r * 0.012f, paint); // punta de la aguja
            canvas.restore();

            // Base del pivote: anillo, cúpula metálica, tornillos
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.argb(80, 0, 0, 0));
            canvas.drawCircle(px + r * 0.01f, py + r * 0.025f, r * 0.115f, paint);
            paint.setShader(new RadialGradient(px - r * 0.04f, py - r * 0.04f, r * 0.16f,
                    new int[]{metal(0.85f), metal(0.30f)}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, r * 0.112f, paint);
            paint.setShader(new RadialGradient(px - r * 0.025f, py - r * 0.025f, r * 0.10f,
                    new int[]{metal(1f), metal(0.45f)}, null, Shader.TileMode.CLAMP));
            canvas.drawCircle(px, py, r * 0.078f, paint);
            paint.setShader(null);
            paint.setColor(metal(0.25f));
            for (int i = 0; i < 3; i++) {
                double a = Math.toRadians(90 + i * 120);
                canvas.drawCircle(px + (float) Math.cos(a) * r * 0.095f,
                        py + (float) Math.sin(a) * r * 0.095f, r * 0.011f, paint);
            }
            paint.setColor(metal(0.15f));
            canvas.drawCircle(px, py, r * 0.026f, paint);
            paint.setColor(metal(0.95f));
            canvas.drawCircle(px - r * 0.008f, py - r * 0.008f, r * 0.010f, paint);
        }
    }

    /** Icono fino dibujado con Canvas (sin emoji). No enfocable. */
    class IconView extends View {
        String kind; private boolean active = false, filled = false;
        private boolean forceWhite = false; // sobre video: iconos blancos en cualquier tema
        void setForceWhite(boolean w) { if (forceWhite != w) { forceWhite = w; invalidate(); } }
        private String label = "", badge = "";
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        IconView(String kind) {
            super(MainActivity.this);
            this.kind = kind;
            setFocusable(false);
            setFocusableInTouchMode(false);
            setClickable(true);
        }
        void setKind(String k) { if (!k.equals(kind)) { kind = k; invalidate(); } }
        void setActive(boolean a) { if (active != a) { active = a; invalidate(); } }
        void setFilled(boolean f) { if (filled != f) { filled = f; invalidate(); } }
        void setLabel(String l) { label = l; invalidate(); }
        void setBadge(String b) { badge = b; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float w = getWidth(), h = getHeight();
            float cx = w / 2f, cy = h / 2f;
            float u = Math.min(w, h) / 48f; // unidad de diseño
            int col = active ? T().accent : (forceWhite ? Color.WHITE : T().text);
            p.setShader(null);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            p.setColor(col);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * u);
            Path path = new Path();
            switch (kind) {
                case "chevron":
                    path.moveTo(cx - 9 * u, cy - 4 * u);
                    path.lineTo(cx, cy + 5 * u);
                    path.lineTo(cx + 9 * u, cy - 4 * u);
                    c.drawPath(path, p); break;
                case "share":
                    path.moveTo(cx - 3 * u, cy + 11 * u);
                    path.quadTo(cx - 3 * u, cy - 2 * u, cx + 8 * u, cy - 7 * u);
                    c.drawPath(path, p);
                    path.reset();
                    path.moveTo(cx + 1 * u, cy - 12 * u);
                    path.lineTo(cx + 11 * u, cy - 12 * u);
                    path.lineTo(cx + 11 * u, cy - 2 * u);
                    c.drawPath(path, p); break;
                case "eq":
                    float[] xs = {-10, 0, 10}; float[] ys = {-3, 5, -7};
                    for (int i = 0; i < 3; i++) {
                        c.drawLine(cx + xs[i] * u, cy - 12 * u, cx + xs[i] * u, cy + 12 * u, p);
                        p.setStyle(Paint.Style.FILL);
                        c.drawCircle(cx + xs[i] * u, cy + ys[i] * u, 3.4f * u, p);
                        p.setStyle(Paint.Style.STROKE);
                    }
                    break;
                case "ab":
                    p.setStyle(Paint.Style.FILL);
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    p.setTextSize(15 * u);
                    p.setTextAlign(Paint.Align.CENTER);
                    c.drawText("A⇄B", cx, cy + 5.5f * u, p);
                    break;
                case "speed":
                    c.drawArc(new RectF(cx - 13 * u, cy - 14 * u, cx + 13 * u, cy + 12 * u),
                            150, 240, false, p);
                    double na = Math.toRadians(150 + 240 * 0.62);
                    c.drawLine(cx, cy - 1 * u,
                            cx + (float) Math.cos(na) * 9 * u, cy - 1 * u + (float) Math.sin(na) * 9 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    c.drawCircle(cx, cy - 1 * u, 2.6f * u, p);
                    p.setTypeface(Typeface.DEFAULT_BOLD);
                    p.setTextSize(11.5f * u);
                    p.setTextAlign(Paint.Align.CENTER);
                    c.drawText(label, cx, cy + 20 * u, p);
                    break;
                case "heart":
                    path.moveTo(cx, cy + 12 * u);
                    path.cubicTo(cx - 16 * u, cy + 1 * u, cx - 11 * u, cy - 12 * u, cx, cy - 5 * u);
                    path.cubicTo(cx + 11 * u, cy - 12 * u, cx + 16 * u, cy + 1 * u, cx, cy + 12 * u);
                    if (filled) { p.setStyle(Paint.Style.FILL); c.drawPath(path, p); }
                    else c.drawPath(path, p);
                    break;
                case "dots":
                    p.setStyle(Paint.Style.FILL);
                    for (int i = -1; i <= 1; i++) c.drawCircle(cx, cy + i * 9 * u, 2.5f * u, p);
                    break;
                case "shuffle":
                    path.moveTo(cx - 13 * u, cy - 8 * u);
                    path.cubicTo(cx - 2 * u, cy - 8 * u, cx + 2 * u, cy + 8 * u, cx + 10 * u, cy + 8 * u);
                    c.drawPath(path, p);
                    path.reset();
                    path.moveTo(cx - 13 * u, cy + 8 * u);
                    path.cubicTo(cx - 2 * u, cy + 8 * u, cx + 2 * u, cy - 8 * u, cx + 10 * u, cy - 8 * u);
                    c.drawPath(path, p);
                    arrowHead(c, cx + 13 * u, cy + 8 * u, 0, u);
                    arrowHead(c, cx + 13 * u, cy - 8 * u, 0, u);
                    break;
                case "repeat":
                    c.drawArc(new RectF(cx - 12 * u, cy - 10 * u, cx + 12 * u, cy + 10 * u),
                            -35, 215, false, p);
                    c.drawArc(new RectF(cx - 12 * u, cy - 10 * u, cx + 12 * u, cy + 10 * u),
                            145, 215, false, p);
                    arrowHead(c, cx + 12.5f * u, cy - 6 * u, 65, u);
                    arrowHead(c, cx - 12.5f * u, cy + 6 * u, 245, u);
                    if (!badge.isEmpty()) {
                        p.setStyle(Paint.Style.FILL);
                        p.setTypeface(Typeface.DEFAULT_BOLD);
                        p.setTextSize(13 * u);
                        p.setTextAlign(Paint.Align.CENTER);
                        c.drawText(badge, cx, cy + 4.5f * u, p);
                    }
                    break;
                case "prev": case "next": {
                    float dir = kind.equals("prev") ? 1 : -1; // prev: barra izq + triángulo a la izq; next: espejo
                    p.setStyle(Paint.Style.FILL);
                    path.moveTo(cx + dir * 11 * u, cy - 11 * u);
                    path.lineTo(cx - dir * 6 * u, cy);
                    path.lineTo(cx + dir * 11 * u, cy + 11 * u);
                    path.close();
                    c.drawPath(path, p);
                    c.drawRect(cx - dir * 12 * u - 1.8f * u, cy - 11 * u,
                            cx - dir * 12 * u + 1.8f * u, cy + 11 * u, p);
                    break;
                }
                case "play": case "pause": case "loading": {
                    float rad = Math.min(w, h) / 2f - 3 * u;
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(2.2f * u);
                    p.setShadowLayer(6 * u, 0, 3 * u, Color.argb(70, 0, 0, 0));
                    c.drawCircle(cx, cy, rad, p);
                    p.clearShadowLayer();
                    p.setStyle(Paint.Style.FILL);
                    if (kind.equals("play")) {
                        path.moveTo(cx - 8 * u, cy - 13 * u);
                        path.lineTo(cx + 14 * u, cy);
                        path.lineTo(cx - 8 * u, cy + 13 * u);
                        path.close();
                        c.drawPath(path, p);
                    } else if (kind.equals("pause")) {
                        c.drawRoundRect(new RectF(cx - 11 * u, cy - 13 * u, cx - 3.5f * u, cy + 13 * u),
                                2 * u, 2 * u, p);
                        c.drawRoundRect(new RectF(cx + 3.5f * u, cy - 13 * u, cx + 11 * u, cy + 13 * u),
                                2 * u, 2 * u, p);
                    } else {
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(3 * u);
                        c.drawArc(new RectF(cx - 11 * u, cy - 11 * u, cx + 11 * u, cy + 11 * u),
                                -60, 260, false, p);
                    }
                    break;
                }
                case "queue":
                    for (int i = -1; i <= 1; i++)
                        c.drawLine(cx - 13 * u, cy + i * 8 * u, cx + 3 * u, cy + i * 8 * u, p);
                    p.setStyle(Paint.Style.FILL);
                    path.moveTo(cx + 7 * u, cy - 6 * u);
                    path.lineTo(cx + 15 * u, cy);
                    path.lineTo(cx + 7 * u, cy + 6 * u);
                    path.close();
                    c.drawPath(path, p);
                    break;
                default:
                    c.drawCircle(cx, cy, 5 * u, p);
            }
        }
        private void arrowHead(Canvas c, float x, float y, float deg, float u) {
            c.save();
            c.translate(x, y);
            c.rotate(deg);
            Path a = new Path();
            a.moveTo(2 * u, 0);
            a.lineTo(-6 * u, -4.5f * u);
            a.lineTo(-6 * u, 4.5f * u);
            a.close();
            p.setStyle(Paint.Style.FILL);
            c.drawPath(a, p);
            p.setStyle(Paint.Style.STROKE);
            c.restore();
        }
    }

    static String fmtTime(long ms) {
        long s = Math.max(0, ms) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%d:%02d", m, sec);
    }
    static String stripExt(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    // ---------- Estado ----------
    private final List<Track> musicTracks = new ArrayList<>();
    private final List<Track> videoTracks = new ArrayList<>();
    private final List<Object> visibleRows = new ArrayList<>(); // Track | Group | Playlist | String
    private List<Track> queue = new ArrayList<>();
    private int queueIndex = -1;
    private int navSection = 0; // 0 Música, 1 Video, 2 Temas
    private int musicTab = 0;   // 0 Canciones 1 Listas 2 Álbumes 3 Artistas 4 Carpetas
    private String detailTitle = null;
    private List<Track> detailTracks = null;
    private Playlist detailPlaylist = null;
    private boolean detailFavorites = false;
    private int sortMode = 0; // 0 título, 1 artista, 2 duración, 3 recientes
    private boolean loading = false, askedPermsOnce = false;
    // Selección múltiple para eliminar archivos (v1.5)
    private boolean selectionMode = false;
    private final Set<String> selectedKeys = new LinkedHashSet<>();
    private List<Track> pendingDelete = null;

    private final List<Playlist> playlists = new ArrayList<>();
    private final Set<String> favorites = new HashSet<>();

    private MediaPlayer player; // referencia de solo lectura al reproductor del servicio
    private PlaybackService playback;
    private boolean playbackBound = false, askedNotifPerm = false;
    private final ServiceConnection playbackConn = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            playback = ((PlaybackService.LocalBinder) binder).getService();
            playbackBound = true;
            playback.setListener(new PlaybackService.Listener() {
                @Override public void onStateChanged() { runOnUiThread(() -> syncFromService()); }
                @Override public void onError(String mensaje) {
                    runOnUiThread(() -> {
                        toast(mensaje);
                        if (vinylView != null) vinylView.setSpinning(false);
                        syncFromService();
                    });
                }
            });
            player = playback.player;
            // Al reabrir, la UI refleja lo que ya suena sin reiniciar la canción.
            syncFromService();
            if (getIntent() != null && getIntent().getBooleanExtra(PlaybackService.EXTRA_OPEN_NOW, false)
                    && currentTrack() != null) showNowPlaying();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            playbackBound = false; playback = null; player = null;
        }
    };
    /** Copia el estado del servicio (dueño) a los campos que usa la UI. */
    private void syncFromService() {
        if (playback == null) return;
        try {
            player = playback.player;
            queue = new ArrayList<>(playback.queue);
            queueIndex = playback.queueIndex;
            prepared = playback.prepared;
            shuffle = playback.shuffle;
            repeatMode = playback.repeatMode;
            speed = playback.speed;
            abA = playback.abA; abB = playback.abB;
            Track t = currentTrack();
            if (t != null && t.isVideo && surfaceReady && nowVisible && surfaceHolder != null)
                playback.attachSurface(surfaceHolder.getSurface());
            updateMiniBar();
            if (adapter != null) adapter.notifyDataSetChanged();
            if (nowVisible && t != null) updateNowPlaying();
            if (nowVisible && t == null) hideNowPlaying();
            syncPlaybackUi();
            handler.removeCallbacks(ticker);
            if (t != null) handler.post(ticker);
        } catch (Exception ignored) {}
    }
    private void ensurePlaybackService() {
        try {
            Intent i = new Intent(this, PlaybackService.class);
            startService(i);
            bindService(i, playbackConn, Context.BIND_AUTO_CREATE);
        } catch (Exception ignored) {}
    }
    private void askNotificationPermissionOnce() {
        try {
            if (Build.VERSION.SDK_INT >= 33 && !askedNotifPerm
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                       != PackageManager.PERMISSION_GRANTED) {
                askedNotifPerm = true;
                toast("Permite las notificaciones para controlar la música desde la barra y la pantalla de bloqueo. Sin el permiso, igual sigue sonando en segundo plano.");
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2002);
            }
        } catch (Exception ignored) {}
    }
    private boolean prepared = false, shuffle = false;
    private int repeatMode = 0;
    private float speed = 1f;
    private int abA = -1, abB = -1;
    private final Random random = new Random();

    // Vistas
    private FrameLayout rootFrame;
    private LinearLayout listRoot, nowRoot, permPanel, detailBar, bottomNav, miniBar, selectionBar;
    private TextView selectionCount;
    private TextView headerTitle, headerSubtitle, statusText, permText, detailTitleView, miniTitle, miniArtist;
    private EditText searchBox;
    private ListView listView;
    private ArrayAdapter<Object> adapter;
    private final List<Button> tabButtons = new ArrayList<>();
    private final List<Button> navButtons = new ArrayList<>();
    private ImageView miniCover;
    private Button miniPlayBtn;
    private ProgressBar miniProgress;
    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private boolean surfaceReady = false, nowVisible = false, seekingNow = false;
    private VinylView vinylView;
    private FrameLayout artContainer;
    private TextView bigTitle, bigArtist, nowTimeCur, nowTimeDur, queueLabel;
    private TextView queueTabLabel;
    private IconView queueTabIcon, speedBtn;
    private SeekBar nowSeek;
    private IconView nowPlayBtn, nowShuffleBtn, nowRepeatBtn, favBtn, abBtn;
    private ListView queueList;
    private ArrayAdapter<Track> queueAdapter;
    private LinearLayout panelArea;
    // Video a pantalla completa (v1.6): mismos controles sobre el video
    private LinearLayout nowTopBar, nowActions, nowTimeRow, nowControls, nowQueueTab;
    private FrameLayout videoRoot;
    private LinearLayout videoOverlay;
    private View videoSpacer;
    private final List<IconView> nowIcons = new ArrayList<>();
    private boolean videoMode = false, videoControlsVisible = true;
    private int videoW = 0, videoH = 0;
    private String videoKey = "";
    private final Runnable hideVideoControlsRunnable = this::autoHideVideoControls;
    private int nowPanel = 2; // 1 cola, 2 ninguno (vinilo grande)
    private final List<Track> upNextTracks = new ArrayList<>();
    private final List<Integer> upNextIndices = new ArrayList<>();
    private String artworkKey = "";
    private int dominantColor = 0;

    private final Map<String, Bitmap> thumbCache = new HashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() { updateProgress(); handler.postDelayed(this, 400); }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            loadPrefs();
            buildUi();
            ensurePlaybackService();
            handleViewIntent(getIntent());
            startLibraryFlow();
        } catch (Exception e) {
            toast("OctaPlayer tuvo un problema al iniciar: " + safeMsg(e));
        }
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent);
        try {
            handleViewIntent(intent);
            if (intent != null && intent.getBooleanExtra(PlaybackService.EXTRA_OPEN_NOW, false)) {
                syncFromService();
                if (currentTrack() != null) showNowPlaying();
            }
        } catch (Exception ignored) {}
    }
    @Override public void onBackPressed() {
        if (selectionMode) exitSelection();
        else if (nowVisible) hideNowPlaying();
        else if (detailTitle != null) { clearDetail(); refreshList(); }
        else super.onBackPressed();
    }
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        // La actividad NO se recrea al girar (configChanges en el manifiesto):
        // el video sigue en el servicio y solo se reajusta el tamaño.
        try {
            adjustNowLayout();
            if (videoMode) { fitVideoSurface(); adjustVideoPanelHeight(); }
        } catch (Exception ignored) {}
    }
    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        // Cualquier toque sobre los controles de video reinicia el temporizador
        // de ocultado (el toque en zona vacía lo maneja videoRoot: muestra/oculta).
        try {
            if (videoMode && nowVisible && videoControlsVisible
                    && ev.getActionMasked() == MotionEvent.ACTION_DOWN)
                scheduleHideVideoControls();
        } catch (Exception ignored) {}
        return super.dispatchTouchEvent(ev);
    }
    @Override protected void onResume() {
        super.onResume();
        try {
            if (videoMode && nowVisible) scheduleHideVideoControls();
            if ((canReadAudio() || canReadVideo()) && musicTracks.isEmpty() && videoTracks.isEmpty() && !loading)
                loadLibrary();
        } catch (Exception ignored) {}
    }
    @Override protected void onDestroy() {
        handler.removeCallbacks(ticker);
        // NO se libera el reproductor: vive en el servicio y sigue sonando
        // aunque la Activity se cierre. Solo se desenlaza la UI.
        if (playback != null) playback.setListener(null);
        if (playbackBound) { try { unbindService(playbackConn); } catch (Exception ignored) {} playbackBound = false; }
        // Sin pista cargada no hace falta servicio; con pista, sigue sonando.
        if (playback == null || playback.currentTrack() == null)
            try { stopService(new Intent(this, PlaybackService.class)); } catch (Exception ignored) {}
        super.onDestroy();
    }
    private String safeMsg(Exception e) {
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Exception ignored) {}
    }

    // ---------- Preferencias: tema, favoritos, listas ----------
    private SharedPreferences prefs() { return getSharedPreferences("octaplayer", MODE_PRIVATE); }
    private void loadPrefs() {
        try {
            themeIndex = prefs().getInt("theme", 0);
            JSONArray fav = new JSONArray(prefs().getString("favorites", "[]"));
            for (int i = 0; i < fav.length(); i++) favorites.add(fav.optString(i));
            JSONArray pls = new JSONArray(prefs().getString("playlists", "[]"));
            for (int i = 0; i < pls.length(); i++) {
                JSONObject o = pls.optJSONObject(i);
                if (o == null) continue;
                Playlist p = new Playlist(o.optString("name", "Lista"));
                JSONArray u = o.optJSONArray("uris");
                if (u != null) for (int j = 0; j < u.length(); j++) p.uris.add(u.optString(j));
                playlists.add(p);
            }
        } catch (Exception ignored) {}
    }
    private void savePrefs() {
        try {
            JSONArray fav = new JSONArray();
            for (String f : favorites) fav.put(f);
            JSONArray pls = new JSONArray();
            for (Playlist p : playlists) {
                JSONObject o = new JSONObject();
                o.put("name", p.name);
                JSONArray u = new JSONArray();
                for (String s : p.uris) u.put(s);
                o.put("uris", u);
                pls.put(o);
            }
            prefs().edit().putInt("theme", themeIndex)
                    .putString("favorites", fav.toString())
                    .putString("playlists", pls.toString()).apply();
        } catch (Exception ignored) {}
    }
    private boolean isFavorite(Track t) { return t != null && favorites.contains(t.key()); }
    private void toggleFavorite(Track t) {
        if (t == null) return;
        if (favorites.contains(t.key())) { favorites.remove(t.key()); toast("Quitado de Favoritos"); }
        else { favorites.add(t.key()); toast("Agregado a Favoritos ♥"); }
        savePrefs(); syncPlaybackUi();
        if (detailFavorites) { detailTracks = favoriteTracks(); refreshList(); }
    }
    private List<Track> favoriteTracks() {
        List<Track> out = new ArrayList<>();
        for (Track t : musicTracks) if (favorites.contains(t.key())) out.add(t);
        for (Track t : videoTracks) if (favorites.contains(t.key())) out.add(t);
        return out;
    }
    private List<Track> resolvePlaylist(Playlist p) {
        Map<String, Track> byKey = new HashMap<>();
        for (Track t : musicTracks) byKey.put(t.key(), t);
        for (Track t : videoTracks) byKey.put(t.key(), t);
        List<Track> out = new ArrayList<>();
        for (String u : p.uris) { Track t = byKey.get(u); if (t != null) out.add(t); }
        return out;
    }

    // ---------- Permisos ----------
    private boolean granted(String perm) {
        try { return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED; }
        catch (Exception e) { return false; }
    }
    private boolean canReadAudio() {
        if (Build.VERSION.SDK_INT >= 33) return granted(Manifest.permission.READ_MEDIA_AUDIO);
        return granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }
    private boolean canReadVideo() {
        if (Build.VERSION.SDK_INT >= 34)
            return granted(Manifest.permission.READ_MEDIA_VIDEO)
                    || granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        if (Build.VERSION.SDK_INT >= 33) return granted(Manifest.permission.READ_MEDIA_VIDEO);
        return granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }
    private boolean partialVideoOnly() {
        return Build.VERSION.SDK_INT >= 34 && !granted(Manifest.permission.READ_MEDIA_VIDEO)
                && granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
    }
    private void startLibraryFlow() {
        if (canReadAudio() || canReadVideo()) { loadLibrary(); return; }
        showPermPanel("OctaPlayer necesita permiso para leer la música y los videos de tu dispositivo y mostrártelos aquí. No usa internet ni sube nada.");
        if (!askedPermsOnce) {
            askedPermsOnce = true;
            try {
                new AlertDialog.Builder(this)
                        .setTitle("Permiso para tu música y videos")
                        .setMessage("Para mostrarte todos tus archivos de música y video sin que elijas carpetas, OctaPlayer necesita acceso a los archivos multimedia del dispositivo. Todo se queda en tu teléfono o tablet.")
                        .setPositiveButton("Permitir", (d, w) -> requestPerms())
                        .setNegativeButton("Ahora no", null).show();
            } catch (Exception e) { requestPerms(); }
        }
    }
    private void requestPerms() {
        try {
            List<String> perms = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 33) {
                if (!canReadAudio()) perms.add(Manifest.permission.READ_MEDIA_AUDIO);
                if (!granted(Manifest.permission.READ_MEDIA_VIDEO)) perms.add(Manifest.permission.READ_MEDIA_VIDEO);
                if (Build.VERSION.SDK_INT >= 34 && !granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED"))
                    perms.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
            } else if (!canReadAudio()) perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            if (!perms.isEmpty()) requestPermissions(perms.toArray(new String[0]), REQ_PERMS);
            else loadLibrary();
        } catch (Exception e) {
            showPermPanel("No se pudo pedir el permiso (" + safeMsg(e) + "). Puedes concederlo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
        }
    }
    @Override public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        super.onRequestPermissionsResult(rc, p, g);
        if (rc == REQ_WRITE_DELETE) {
            if (granted(Manifest.permission.WRITE_EXTERNAL_STORAGE) && pendingDelete != null)
                deleteDirectly(pendingDelete);
            else {
                toast("Sin permiso de escritura no se eliminó ningún archivo.");
                pendingDelete = null;
            }
            return;
        }
        if (rc != REQ_PERMS) return;
        if (canReadAudio() || canReadVideo()) loadLibrary();
        else {
            showPermPanel("Sin permiso no puedo mostrar tu música ni tus videos. Toca «Pedir permiso» para intentarlo otra vez, o actívalo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
            if (statusText != null) statusText.setText("Permiso denegado.");
        }
    }
    private void showPermPanel(String msg) {
        if (permPanel != null) { permText.setText(msg); permPanel.setVisibility(View.VISIBLE); }
    }
    private void hidePermPanel() { if (permPanel != null) permPanel.setVisibility(View.GONE); }

    // ---------- Helpers de UI ----------
    private GradientDrawable roundBg(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(radiusDp));
        return d;
    }
    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(T().text); b.setAllCaps(false);
        b.setBackground(roundBg(T().surface, 10));
        b.setStateListAnimator(null);
        return b;
    }
    private Button makeIconButton(String text, int sizeSp) {
        Button b = makeButton(text);
        b.setTextSize(sizeSp);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setPadding(dp(4), dp(4), dp(4), dp(4));
        return b;
    }
    private TextView makeText(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }
    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    private void buildUi() {
        String savedSearch = searchBox == null ? "" : searchBox.getText().toString();
        tabButtons.clear(); navButtons.clear();
        listRoot = new LinearLayout(this);
        listRoot.setOrientation(LinearLayout.VERTICAL);
        listRoot.setBackgroundColor(T().bg);
        int pad = dp(14);
        listRoot.setPadding(pad, pad, pad, 0);

        // Encabezado
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout headTexts = new LinearLayout(this);
        headTexts.setOrientation(LinearLayout.VERTICAL);
        headerTitle = makeText("OctaPlayer", 26, T().accent, true);
        headerSubtitle = makeText("Tu reproductor de música sin anuncios, libre como siempre has querido", 13, T().sub, false);
        headTexts.addView(headerTitle);
        headTexts.addView(headerSubtitle);
        head.addView(headTexts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button refreshBtn = makeIconButton("↻", 20);
        refreshBtn.setContentDescription("Recargar biblioteca");
        refreshBtn.setOnClickListener(v -> {
            if (canReadAudio() || canReadVideo()) loadLibrary(); else startLibraryFlow();
        });
        head.addView(refreshBtn, lp(dp(48), dp(48), 0));
        listRoot.addView(head);

        // Pestañas de música (desplazables)
        HorizontalScrollView tabScroll = new HorizontalScrollView(this);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(6), 0, dp(6));
        String[] tabNames = {"Canciones", "Listas de reproducción", "Álbumes", "Artistas", "Carpetas"};
        for (int i = 0; i < tabNames.length; i++) {
            final int idx = i;
            Button b = makeButton(tabNames[i]);
            b.setTextSize(15);
            b.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams blp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
            blp.setMargins(0, 0, dp(8), 0);
            tabs.addView(b, blp);
            tabButtons.add(b);
            b.setOnClickListener(v -> {
                exitSelection();
                musicTab = idx; clearDetail(); refreshList();
            });
        }
        tabScroll.addView(tabs);
        tabScroll.setTag("musicTabs");
        listRoot.addView(tabScroll);

        // Panel de permiso
        permPanel = new LinearLayout(this);
        permPanel.setOrientation(LinearLayout.VERTICAL);
        permPanel.setBackground(roundBg(T().surface, 12));
        permPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        permPanel.setVisibility(View.GONE);
        permText = makeText("", 14, T().text, false);
        permPanel.addView(permText);
        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permRow.setPadding(0, dp(8), 0, 0);
        Button askBtn = makeButton("Pedir permiso");
        askBtn.setTextColor(T().accent);
        Button settingsBtn = makeButton("Ir a Ajustes");
        LinearLayout.LayoutParams plp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.setMargins(0, 0, dp(6), 0);
        permRow.addView(askBtn, plp);
        permRow.addView(settingsBtn, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        permPanel.addView(permRow);
        LinearLayout.LayoutParams ppLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        ppLp.setMargins(0, dp(4), 0, dp(8));
        listRoot.addView(permPanel, ppLp);
        askBtn.setOnClickListener(v -> requestPerms());
        settingsBtn.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception e) { toast("Abre Ajustes › Aplicaciones › OctaPlayer › Permisos."); }
        });

        // Buscador + Aleatorio + orden
        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(0, dp(4), 0, dp(4));
        searchBox = new EditText(this);
        searchBox.setHint("Buscar canciones…");
        searchBox.setHintTextColor(T().sub);
        searchBox.setTextColor(T().text);
        searchBox.setBackground(roundBg(T().surface, 12));
        searchBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        searchBox.setSingleLine(true);
        searchBox.setText(savedSearch);
        LinearLayout.LayoutParams slp = lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        slp.setMargins(0, 0, dp(8), 0);
        searchRow.addView(searchBox, slp);
        Button shuffleAllBtn = makeButton("🔀 Aleatorio");
        shuffleAllBtn.setTextColor(T().accent);
        shuffleAllBtn.setTypeface(Typeface.DEFAULT_BOLD);
        searchRow.addView(shuffleAllBtn, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        Button sortBtn = makeIconButton("⇅", 20);
        sortBtn.setContentDescription("Ordenar");
        searchRow.addView(sortBtn, lp(dp(44), dp(48), 0));
        listRoot.addView(searchRow);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { refreshList(); }
            public void afterTextChanged(Editable s) {}
        });
        shuffleAllBtn.setOnClickListener(v -> playShuffleAll());
        sortBtn.setOnClickListener(v -> showSortDialog());

        // Barra de detalle (álbum/artista/carpeta/lista)
        detailBar = new LinearLayout(this);
        detailBar.setOrientation(LinearLayout.HORIZONTAL);
        detailBar.setGravity(Gravity.CENTER_VERTICAL);
        detailBar.setVisibility(View.GONE);
        Button detailBack = makeIconButton("←", 20);
        detailBack.setOnClickListener(v -> { exitSelection(); clearDetail(); refreshList(); });
        detailBar.addView(detailBack, lp(dp(48), dp(48), 0));
        detailTitleView = makeText("", 17, T().text, true);
        detailTitleView.setSingleLine(true);
        detailTitleView.setEllipsize(android.text.TextUtils.TruncateAt.END);
        detailBar.addView(detailTitleView, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        listRoot.addView(detailBar);

        // Barra de selección múltiple (v1.5): conteo, todas, eliminar, cancelar
        selectionBar = new LinearLayout(this);
        selectionBar.setOrientation(LinearLayout.HORIZONTAL);
        selectionBar.setGravity(Gravity.CENTER_VERTICAL);
        selectionBar.setBackground(roundBg(T().surface2, 12));
        selectionBar.setPadding(dp(6), dp(4), dp(6), dp(4));
        selectionBar.setVisibility(View.GONE);
        Button selCancel = makeIconButton("✕", 18);
        selCancel.setContentDescription("Cancelar selección");
        selCancel.setFocusable(false);
        selCancel.setOnClickListener(v -> exitSelection());
        selectionBar.addView(selCancel, lp(dp(44), dp(48), 0));
        selectionCount = makeText("0 seleccionadas", 15, T().text, true);
        selectionBar.addView(selectionCount, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button selAll = makeButton("Todas");
        selAll.setFocusable(false);
        selAll.setOnClickListener(v -> selectAllVisible());
        selectionBar.addView(selAll, lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0));
        Button selDelete = makeButton("🗑 Eliminar");
        selDelete.setTextColor(Color.parseColor("#FF5252"));
        selDelete.setTypeface(Typeface.DEFAULT_BOLD);
        selDelete.setFocusable(false);
        selDelete.setOnClickListener(v -> confirmDelete(selectedTracks()));
        LinearLayout.LayoutParams sdLp = lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        sdLp.setMargins(dp(6), 0, 0, 0);
        selectionBar.addView(selDelete, sdLp);
        LinearLayout.LayoutParams sbLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        sbLp.setMargins(0, dp(4), 0, dp(4));
        listRoot.addView(selectionBar, sbLp);

        statusText = makeText("Cargando tu biblioteca…", 13, T().sub, false);
        statusText.setPadding(0, dp(6), 0, dp(4));
        listRoot.addView(statusText);

        listView = new ListView(this);
        listView.setBackgroundColor(T().bg);
        listView.setDividerHeight(0);
        adapter = new ArrayAdapter<Object>(this, 0, visibleRows) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                return buildRow(pos, cv);
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((p, v, pos, id) -> onRowClick(pos));
        listView.setOnItemLongClickListener((p, v, pos, id) -> onRowLongClick(pos));
        listRoot.addView(listView, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Mini-reproductor píldora
        miniBar = buildMiniBar();
        LinearLayout.LayoutParams miniLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        miniLp.setMargins(0, dp(6), 0, dp(6));
        listRoot.addView(miniBar, miniLp);

        // Navegación inferior
        bottomNav = new LinearLayout(this);
        bottomNav.setOrientation(LinearLayout.HORIZONTAL);
        bottomNav.setBackgroundColor(T().surface);
        bottomNav.setPadding(dp(6), dp(4), dp(6), dp(6));
        String[] navNames = {"🎵\nOctaPlayer", "🎬\nVideo", "🎨\nTemas"};
        for (int i = 0; i < navNames.length; i++) {
            final int idx = i;
            Button b = makeButton(navNames[i]);
            b.setTextSize(13);
            b.setBackgroundColor(Color.TRANSPARENT);
            bottomNav.addView(b, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            navButtons.add(b);
            b.setOnClickListener(v -> {
                exitSelection();
                navSection = idx; clearDetail(); refreshList();
            });
        }
        LinearLayout.LayoutParams navLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 0);
        navLp.setMargins(-pad, 0, -pad, 0);
        listRoot.addView(bottomNav, navLp);

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(T().bg);
        rootFrame.addView(listRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildNowUi();
        rootFrame.addView(nowRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootFrame.addView(videoRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (nowVisible) nowRoot.setVisibility(View.VISIBLE);
        setContentView(rootFrame);
        refreshList();
        updateSelectionBar();
        syncPlaybackUi();
        updateMiniBar();
        if (nowVisible) updateNowPlaying();
    }

    private LinearLayout buildMiniBar() {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setBackground(roundBg(T().surface2, 28));
        pill.setVisibility(View.GONE);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(6), dp(8), dp(2));
        miniCover = new ImageView(this);
        miniCover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(T().surface);
        miniCover.setBackground(oval);
        miniCover.setClipToOutline(true);
        LinearLayout.LayoutParams clp = lp(dp(46), dp(46), 0);
        clp.setMargins(0, 0, dp(10), 0);
        row.addView(miniCover, clp);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        miniTitle = makeText("", 15, T().text, true);
        miniTitle.setSingleLine(true);
        miniTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniArtist = makeText("", 12, T().sub, false);
        miniArtist.setSingleLine(true);
        miniArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        texts.addView(miniTitle);
        texts.addView(miniArtist);
        row.addView(texts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        miniPlayBtn = makeIconButton("▶", 24);
        miniPlayBtn.setTextColor(T().accent);
        miniPlayBtn.setOnClickListener(v -> togglePlay());
        row.addView(miniPlayBtn, lp(dp(52), dp(52), 0));
        Button queueBtn = makeIconButton("☰▶", 16);
        queueBtn.setContentDescription("Cola de reproducción");
        queueBtn.setOnClickListener(v -> showQueueDialog());
        row.addView(queueBtn, lp(dp(52), dp(52), 0));
        pill.addView(row);
        miniProgress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        miniProgress.setMax(1000);
        miniProgress.setProgressTintList(ColorStateList.valueOf(T().accent));
        miniProgress.setProgressBackgroundTintList(ColorStateList.valueOf(T().surface));
        LinearLayout.LayoutParams prLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(3), 0);
        prLp.setMargins(dp(20), 0, dp(20), dp(6));
        pill.addView(miniProgress, prLp);
        pill.setOnClickListener(v -> { if (currentTrack() != null) showNowPlaying(); });
        return pill;
    }

    private void updateMiniBar() {
        try {
            Track t = currentTrack();
            if (miniBar == null) return;
            if (t == null) { miniBar.setVisibility(View.GONE); return; }
            miniBar.setVisibility(View.VISIBLE);
            miniTitle.setText(t.title);
            miniArtist.setText(t.artistOrUnknown());
            loadThumb(t, miniCover);
        } catch (Exception ignored) {}
    }

    private void showQueueDialog() {
        try {
            if (queue.isEmpty()) { toast("La cola está vacía."); return; }
            String[] items = new String[queue.size()];
            for (int i = 0; i < queue.size(); i++)
                items[i] = (i == queueIndex ? "▶ " : "") + queue.get(i).title + " — " + queue.get(i).artistOrUnknown();
            new AlertDialog.Builder(this)
                    .setTitle("Cola de reproducción")
                    .setItems(items, (d, which) -> {
                        if (which >= 0 && which < queue.size()) { queueIndex = which; playCurrent(); }
                    })
                    .setNegativeButton("Cerrar", null).show();
        } catch (Exception e) { toast("No se pudo abrir la cola."); }
    }
    private void showSortDialog() {
        String[] opts = {"Título (A–Z)", "Artista (A–Z)", "Duración (menor a mayor)", "Más recientes"};
        new AlertDialog.Builder(this).setTitle("Ordenar por")
                .setSingleChoiceItems(opts, sortMode, (d, which) -> {
                    sortMode = which; d.dismiss(); refreshList();
                }).setNegativeButton("Cancelar", null).show();
    }
    private void playShuffleAll() {
        try {
            List<Track> source = currentTrackSource();
            if (source.isEmpty()) { toast("No hay pistas para reproducir aquí."); return; }
            queue = new ArrayList<>(source);
            Collections.shuffle(queue, random);
            queueIndex = 0;
            shuffle = true;
            playCurrent();
            showNowPlaying();
        } catch (Exception e) { toast("No se pudo reproducir: " + safeMsg(e)); }
    }
    private List<Track> currentTrackSource() {
        if (detailTracks != null) return detailTracks;
        if (navSection == 1) return videoTracks;
        if (navSection == 0 && musicTab == 0) return musicTracks;
        return musicTracks;
    }

    // ---------- Lista principal ----------
    private void clearDetail() {
        detailTitle = null; detailTracks = null; detailPlaylist = null; detailFavorites = false;
    }
    private Comparator<Track> trackComparator() {
        switch (sortMode) {
            case 1: return Comparator.comparing((Track t) -> t.artistOrUnknown().toLowerCase(Locale.ROOT))
                    .thenComparing(t -> t.title.toLowerCase(Locale.ROOT));
            case 2: return Comparator.comparingLong(t -> t.durationMs < 0 ? Long.MAX_VALUE : t.durationMs);
            case 3: return Comparator.comparingLong((Track t) -> t.dateAdded).reversed();
            default: return Comparator.comparing(t -> t.title.toLowerCase(Locale.ROOT));
        }
    }
    private boolean matches(Track t, String q) {
        return q.isEmpty()
                || t.title.toLowerCase(Locale.ROOT).contains(q)
                || t.artistOrUnknown().toLowerCase(Locale.ROOT).contains(q)
                || (t.album != null && t.album.toLowerCase(Locale.ROOT).contains(q))
                || (t.fileName != null && t.fileName.toLowerCase(Locale.ROOT).contains(q))
                || (t.bucket != null && t.bucket.toLowerCase(Locale.ROOT).contains(q));
    }
    private List<Group> groupBy(int kind) {
        Map<String, Group> map = new LinkedHashMap<>();
        for (Track t : musicTracks) {
            String k;
            if (kind == 2) k = (t.album == null || t.album.isEmpty() || "<unknown>".equals(t.album)) ? "Álbum desconocido" : t.album;
            else if (kind == 3) k = t.artistOrUnknown();
            else k = (t.bucket == null || t.bucket.isEmpty()) ? "Sin carpeta" : t.bucket;
            Group g = map.get(k);
            if (g == null) { g = new Group(k); map.put(k, g); }
            g.tracks.add(t);
        }
        List<Group> out = new ArrayList<>(map.values());
        Collections.sort(out, Comparator.comparing(g -> g.name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private void refreshList() {
        try {
            // Encabezado y pestañas
            headerTitle.setText(navSection == 1 ? "Video" : navSection == 2 ? "Temas" : "OctaPlayer");
            headerTitle.setTextColor(navSection == 0 ? T().accent : T().text);
            headerSubtitle.setVisibility(navSection == 0 ? View.VISIBLE : View.GONE);
            for (int i = 0; i < tabButtons.size(); i++) {
                Button b = tabButtons.get(i);
                boolean sel = navSection == 0 && i == musicTab;
                b.setTextColor(sel ? T().accent : T().sub);
                b.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                b.setBackground(roundBg(sel ? T().surface2 : Color.TRANSPARENT, 10));
                b.setVisibility(navSection == 0 ? View.VISIBLE : View.GONE);
            }
            for (int i = 0; i < navButtons.size(); i++) {
                Button b = navButtons.get(i);
                b.setTextColor(i == navSection ? T().accent : T().sub);
                b.setTypeface(i == navSection ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            }
            searchBox.setHint(navSection == 1 ? "Buscar videos…" : "Buscar canciones…");
            detailBar.setVisibility(detailTitle == null ? View.GONE : View.VISIBLE);
            if (detailTitle != null) detailTitleView.setText(detailTitle);

            String q = searchBox.getText().toString().trim().toLowerCase(Locale.ROOT);
            visibleRows.clear();
            String status = "";

            if (navSection == 2) {
                for (int i = 0; i < THEMES.length; i++) visibleRows.add("theme:" + i);
                status = "Elige un tema para toda la aplicación. Se guarda para la próxima vez.";
            } else if (detailTracks != null) {
                List<Track> sorted = new ArrayList<>(detailTracks);
                Collections.sort(sorted, trackComparator());
                for (Track t : sorted) if (matches(t, q)) visibleRows.add(t);
                status = visibleRows.size() + " pista(s) en «" + detailTitle + "».";
                if (detailTracks.isEmpty()) status = "Esta lista está vacía todavía.";
            } else if (navSection == 1) {
                List<Track> sorted = new ArrayList<>(videoTracks);
                Collections.sort(sorted, trackComparator());
                for (Track t : sorted) if (matches(t, q)) visibleRows.add(t);
                if (!canReadVideo()) status = "Sin permiso de video todavía.";
                else if (videoTracks.isEmpty()) status = loading ? "Cargando…" : "No encontré videos en el dispositivo.";
                else status = visibleRows.size() + " video(s). Toca uno para reproducir.";
            } else if (musicTab == 0) {
                List<Track> sorted = new ArrayList<>(musicTracks);
                Collections.sort(sorted, trackComparator());
                for (Track t : sorted) if (matches(t, q)) visibleRows.add(t);
                if (!canReadAudio()) status = "Sin permiso de música todavía.";
                else if (musicTracks.isEmpty()) status = loading ? "Cargando…" : "No encontré música en el dispositivo.";
                else status = visibleRows.size() + " canción(es). Toca una para reproducir.";
            } else if (musicTab == 1) {
                visibleRows.add("favorites");
                for (Playlist p : playlists) visibleRows.add(p);
                visibleRows.add("newPlaylist");
                status = playlists.isEmpty()
                        ? "Crea tu primera lista de reproducción."
                        : playlists.size() + " lista(s) tuya(s), más Favoritos.";
            } else {
                for (Group g : groupBy(musicTab))
                    if (q.isEmpty() || g.name.toLowerCase(Locale.ROOT).contains(q)) visibleRows.add(g);
                String what = musicTab == 2 ? "álbum(es)" : musicTab == 3 ? "artista(s)" : "carpeta(s)";
                status = visibleRows.isEmpty() && !loading
                        ? "No hay " + what + " para mostrar."
                        : visibleRows.size() + " " + what + ". Toca uno para ver sus pistas.";
            }
            if (adapter != null) adapter.notifyDataSetChanged();
            if (!loading || navSection == 2) statusText.setText(status);
        } catch (Exception e) {
            if (statusText != null) statusText.setText("Problema mostrando la lista: " + safeMsg(e));
        }
    }

    private View buildRow(int pos, View cv) {
        Object item = visibleRows.get(pos);
        LinearLayout row;
        ImageView cover; TextView t1, t2, check; Button menu;
        if (cv instanceof LinearLayout && cv.getTag() instanceof Object[]) {
            row = (LinearLayout) cv;
            Object[] tags = (Object[]) row.getTag();
            cover = (ImageView) tags[0]; t1 = (TextView) tags[1];
            t2 = (TextView) tags[2]; menu = (Button) tags[3]; check = (TextView) tags[4];
        } else {
            row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(7), dp(4), dp(7));
            check = makeText("○", 24, T().sub, false);
            check.setGravity(Gravity.CENTER);
            check.setFocusable(false);
            check.setVisibility(View.GONE);
            row.addView(check, lp(dp(40), dp(54), 0));
            cover = new ImageView(this);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setClipToOutline(true);
            LinearLayout.LayoutParams clp = lp(dp(54), dp(54), 0);
            clp.setMargins(0, 0, dp(12), 0);
            row.addView(cover, clp);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            t1 = makeText("", 16, T().text, false);
            t1.setSingleLine(true);
            t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            t2 = makeText("", 13, T().sub, false);
            t2.setSingleLine(true);
            t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
            texts.addView(t1); texts.addView(t2);
            row.addView(texts, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            menu = makeIconButton("⋮", 20);
            menu.setTextColor(T().sub);
            row.addView(menu, lp(dp(44), dp(54), 0));
            row.setTag(new Object[]{cover, t1, t2, menu, check});
        }
        // v1.3.1: un botón enfocable dentro de la fila bloquea el click de
        // ListView (onItemClick nunca se dispara y no suena nada). El menú ⋮
        // sigue recibiendo su propio click, pero no debe robar el foco.
        row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        menu.setFocusable(false);
        menu.setFocusableInTouchMode(false);
        cover.setBackground(roundBg(T().surface, 10));
        check.setVisibility(View.GONE);
        menu.setVisibility(View.VISIBLE);
        menu.setOnClickListener(null);
        row.setBackgroundColor(T().bg);

        if (item instanceof Track) {
            Track t = (Track) item;
            boolean cur = t == currentTrack();
            t1.setText(t.title);
            t1.setTextColor(cur ? T().accent : T().text);
            t1.setTypeface(cur ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            t2.setText((isFavorite(t) ? "♥ " : "") + t.displaySub());
            t2.setTextColor(T().sub);
            if (cur) row.setBackground(roundBg(T().surface, 12));
            loadThumb(t, cover);
            menu.setOnClickListener(v -> showTrackMenu(t));
            if (selectionMode) {
                boolean sel = selectedKeys.contains(t.key());
                check.setVisibility(View.VISIBLE);
                check.setText(sel ? "☑" : "○");
                check.setTextColor(sel ? T().accent : T().sub);
                menu.setVisibility(View.GONE);
                if (sel) row.setBackground(roundBg(T().surface2, 12));
            }
        } else if (item instanceof Group) {
            Group g = (Group) item;
            t1.setText(g.name);
            t1.setTextColor(T().text);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t2.setText(g.tracks.size() + " pista(s)");
            t2.setTextColor(T().sub);
            if (!g.tracks.isEmpty()) loadThumb(g.tracks.get(0), cover);
            else cover.setImageBitmap(null);
            menu.setVisibility(View.GONE);
        } else if (item instanceof Playlist) {
            Playlist p = (Playlist) item;
            t1.setText("🎧 " + p.name);
            t1.setTextColor(T().text);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t2.setText(resolvePlaylist(p).size() + " pista(s)");
            t2.setTextColor(T().sub);
            List<Track> ts = resolvePlaylist(p);
            if (!ts.isEmpty()) loadThumb(ts.get(0), cover); else cover.setImageBitmap(null);
            menu.setOnClickListener(v -> showPlaylistMenu(p));
        } else if ("favorites".equals(item)) {
            t1.setText("♥ Favoritos");
            t1.setTextColor(T().accent);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t2.setText(favoriteTracks().size() + " pista(s)");
            t2.setTextColor(T().sub);
            cover.setImageBitmap(null);
            menu.setVisibility(View.GONE);
        } else if ("newPlaylist".equals(item)) {
            t1.setText("＋ Nueva lista de reproducción");
            t1.setTextColor(T().accent);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t2.setText("Crea una lista con tus canciones");
            t2.setTextColor(T().sub);
            cover.setImageBitmap(null);
            menu.setVisibility(View.GONE);
        } else if (item instanceof String && ((String) item).startsWith("theme:")) {
            int idx = Integer.parseInt(((String) item).substring(6));
            Theme th = THEMES[idx];
            t1.setText((idx == themeIndex ? "✓ " : "") + th.name);
            t1.setTextColor(idx == themeIndex ? T().accent : T().text);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t2.setText(idx == themeIndex ? "Tema actual" : "Toca para aplicar");
            t2.setTextColor(T().sub);
            cover.setImageBitmap(null);
            GradientDrawable sw = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{th.bg, th.surface2, th.accent});
            sw.setCornerRadius(dp(10));
            cover.setBackground(sw);
            menu.setVisibility(View.GONE);
        }
        return row;
    }

    private void onRowClick(int pos) {
        try {
            if (pos < 0 || pos >= visibleRows.size()) return;
            Object item = visibleRows.get(pos);
            if (selectionMode) {
                if (item instanceof Track) toggleSelected((Track) item);
                return;
            }
            if (item instanceof Track) {
                List<Track> tracks = new ArrayList<>();
                int start = 0;
                for (Object o : visibleRows) {
                    if (o instanceof Track) {
                        if (o == item) start = tracks.size();
                        tracks.add((Track) o);
                    }
                }
                queue = tracks; queueIndex = start;
                playCurrent(); showNowPlaying();
            } else if (item instanceof Group) {
                Group g = (Group) item;
                detailTitle = g.name;
                detailTracks = new ArrayList<>(g.tracks);
                detailPlaylist = null; detailFavorites = false;
                refreshList();
            } else if (item instanceof Playlist) {
                Playlist p = (Playlist) item;
                detailTitle = p.name;
                detailTracks = resolvePlaylist(p);
                detailPlaylist = p; detailFavorites = false;
                refreshList();
            } else if ("favorites".equals(item)) {
                detailTitle = "Favoritos";
                detailTracks = favoriteTracks();
                detailPlaylist = null; detailFavorites = true;
                refreshList();
            } else if ("newPlaylist".equals(item)) {
                createPlaylistDialog(null);
            } else if (item instanceof String && ((String) item).startsWith("theme:")) {
                int idx = Integer.parseInt(((String) item).substring(6));
                if (idx != themeIndex) {
                    themeIndex = idx;
                    savePrefs();
                    buildUi();
                    toast("Tema aplicado: " + THEMES[idx].name);
                }
            }
        } catch (Exception e) {
            toast("No se pudo abrir: " + safeMsg(e));
        }
    }


    // ---------- Selección múltiple y eliminar archivos (v1.5) ----------
    private boolean onRowLongClick(int pos) {
        try {
            if (pos < 0 || pos >= visibleRows.size()) return false;
            Object item = visibleRows.get(pos);
            if (item instanceof Track) {
                if (selectionMode) toggleSelected((Track) item);
                else enterSelection((Track) item);
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }
    private void enterSelection(Track first) {
        selectionMode = true;
        selectedKeys.clear();
        if (first != null) selectedKeys.add(first.key());
        updateSelectionBar();
        if (adapter != null) adapter.notifyDataSetChanged();
        toast("Toca las pistas que quieras eliminar. Mantén presionada una para empezar.");
    }
    private void exitSelection() {
        if (!selectionMode && selectedKeys.isEmpty()) { updateSelectionBar(); return; }
        selectionMode = false;
        selectedKeys.clear();
        updateSelectionBar();
        if (adapter != null) adapter.notifyDataSetChanged();
    }
    private void toggleSelected(Track t) {
        if (t == null) return;
        if (selectedKeys.contains(t.key())) selectedKeys.remove(t.key());
        else selectedKeys.add(t.key());
        updateSelectionBar();
        if (adapter != null) adapter.notifyDataSetChanged();
    }
    private void selectAllVisible() {
        for (Object o : visibleRows)
            if (o instanceof Track) selectedKeys.add(((Track) o).key());
        updateSelectionBar();
        if (adapter != null) adapter.notifyDataSetChanged();
    }
    private void updateSelectionBar() {
        try {
            if (selectionBar == null) return;
            selectionBar.setVisibility(selectionMode ? View.VISIBLE : View.GONE);
            if (selectionCount != null)
                selectionCount.setText(selectedKeys.size() + " seleccionada(s)");
        } catch (Exception ignored) {}
    }
    private List<Track> selectedTracks() {
        List<Track> out = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Track t : musicTracks)
            if (selectedKeys.contains(t.key()) && seen.add(t.key())) out.add(t);
        for (Track t : videoTracks)
            if (selectedKeys.contains(t.key()) && seen.add(t.key())) out.add(t);
        return out;
    }
    private void confirmDelete(List<Track> tracks) {
        try {
            List<Track> list = new ArrayList<>();
            for (Track t : tracks) if (t != null && t.uri != null) list.add(t);
            if (list.isEmpty()) { toast("No seleccionaste ningún archivo."); return; }
            int songs = 0, videos = 0;
            for (Track t : list) { if (t.isVideo) videos++; else songs++; }
            StringBuilder detail = new StringBuilder();
            if (songs > 0) detail.append(songs).append(" canción(es)");
            if (videos > 0) {
                if (detail.length() > 0) detail.append(" y ");
                detail.append(videos).append(" video(s)");
            }
            String msg = "Se eliminarán " + list.size() + " archivo(s) del dispositivo: "
                    + detail + ".\n\n"
                    + "No es solo quitarlos de OctaPlayer ni de una lista: los archivos "
                    + "se borrarán del teléfono/tablet y no se puede deshacer desde la app."
                    + (Build.VERSION.SDK_INT >= 30
                        ? "\n\nAndroid te pedirá confirmar el borrado una vez más." : "");
            new AlertDialog.Builder(this)
                    .setTitle("¿Eliminar " + list.size() + " archivo(s)?")
                    .setMessage(msg)
                    .setPositiveButton("Eliminar", (d, w) -> performDelete(list))
                    .setNegativeButton("Cancelar", null)
                    .show();
        } catch (Exception e) { toast("No se pudo preparar el borrado."); }
    }
    private void performDelete(List<Track> list) {
        pendingDelete = new ArrayList<>(list);
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                // Android 11+: consentimiento del sistema para todo el lote.
                List<Uri> uris = new ArrayList<>();
                for (Track t : list) uris.add(t.uri);
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris);
                startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE, null, 0, 0, 0);
            } else if (Build.VERSION.SDK_INT == 29) {
                deleteDirectly(list); // puede lanzar RecoverableSecurityException
            } else {
                // Android 8-9: hace falta permiso de escritura.
                if (granted(Manifest.permission.WRITE_EXTERNAL_STORAGE)) deleteDirectly(list);
                else requestPermissions(
                        new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE_DELETE);
            }
        } catch (Exception e) {
            pendingDelete = null;
            toast("No se eliminó ningún archivo: " + safeMsg(e));
        }
    }
    /** Borrado directo (Android 10 y anteriores). En Android 10 puede pedir consentimiento. */
    private void deleteDirectly(List<Track> list) {
        List<Track> deleted = new ArrayList<>();
        List<Track> remaining = new ArrayList<>();
        for (Track t : list) {
            try {
                int n = getContentResolver().delete(t.uri, null, null);
                if (n > 0) deleted.add(t); else remaining.add(t);
            } catch (RecoverableSecurityException e) {
                // Android 10: el sistema pide consentimiento para este archivo.
                remaining.add(t);
                for (Track r : list)
                    if (!deleted.contains(r) && !remaining.contains(r)) remaining.add(r);
                pendingDelete = remaining;
                try {
                    startIntentSenderForResult(
                            e.getUserAction().getActionIntent().getIntentSender(),
                            REQ_DELETE_29, null, 0, 0, 0);
                } catch (Exception e2) {
                    toast("Android no permitió pedir el consentimiento; no se eliminó el resto.");
                    afterDelete(deleted, list.size());
                }
                if (!deleted.isEmpty()) afterDeletePartial(deleted);
                return;
            } catch (Exception e) {
                remaining.add(t);
            }
        }
        afterDelete(deleted, list.size());
    }
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        try {
            if (requestCode == REQ_DELETE) {
                List<Track> list = pendingDelete;
                pendingDelete = null;
                if (list == null) return;
                if (resultCode != RESULT_OK) {
                    toast("Cancelaste el borrado en Android: no se eliminó ningún archivo.");
                    return; // la selección se conserva por si quiere reintentar
                }
                // Verificar cuáles ya no existen (resultado parcial honesto).
                List<Track> gone = new ArrayList<>();
                for (Track t : list) if (!mediaExists(t.uri)) gone.add(t);
                afterDelete(gone, list.size());
            } else if (requestCode == REQ_DELETE_29) {
                List<Track> list = pendingDelete;
                pendingDelete = null;
                if (list == null) return;
                if (resultCode != RESULT_OK) {
                    toast("Cancelaste el borrado en Android: no se eliminó el resto.");
                    return;
                }
                deleteDirectly(list);
            }
        } catch (Exception e) {
            toast("Hubo un problema confirmando el borrado; revisa tu biblioteca.");
            loadLibrary();
        }
    }
    private boolean mediaExists(Uri uri) {
        Cursor c = null;
        try {
            c = getContentResolver().query(uri,
                    new String[]{MediaStore.MediaColumns._ID}, null, null, null);
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
    }
    /** Limpieza tras borrar algunos (antes de pedir consentimiento por el resto). */
    private void afterDeletePartial(List<Track> deleted) {
        cleanupDeleted(deleted);
    }
    private void afterDelete(List<Track> deleted, int requested) {
        pendingDelete = null;
        cleanupDeleted(deleted);
        exitSelection();
        if (deleted.size() == requested)
            toast("Se eliminaron " + deleted.size() + " archivo(s) del dispositivo.");
        else if (deleted.isEmpty())
            toast("No se pudo eliminar ningún archivo.");
        else
            toast("Se eliminaron " + deleted.size() + " de " + requested
                    + " archivo(s); el resto no se pudo borrar.");
        loadLibrary();
    }
    private void cleanupDeleted(List<Track> deleted) {
        if (deleted == null || deleted.isEmpty()) return;
        Set<String> keys = new HashSet<>();
        for (Track t : deleted) keys.add(t.key());
        musicTracks.removeIf(t -> keys.contains(t.key()));
        videoTracks.removeIf(t -> keys.contains(t.key()));
        if (detailTracks != null) detailTracks.removeIf(t -> keys.contains(t.key()));
        favorites.removeAll(keys);
        for (Playlist p : playlists) p.uris.removeAll(keys);
        savePrefs();
        for (String k : keys) thumbCache.remove(k);
        selectedKeys.removeAll(keys);
        // Cola/reproducción: el servicio avanza o se detiene limpio.
        if (playback != null) playback.removeTracks(keys);
        else {
            Track cur = currentTrack();
            queue.removeIf(t -> keys.contains(t.key()));
            if (cur != null && keys.contains(cur.key())) queueIndex = -1;
            else if (cur != null) queueIndex = queue.indexOf(cur);
        }
        if (detailFavorites) detailTracks = favoriteTracks();
        else if (detailPlaylist != null) detailTracks = resolvePlaylist(detailPlaylist);
        updateSelectionBar();
        refreshList();
        syncFromService();
    }

    private void showTrackMenu(Track t) {
        try {
            List<String> opts = new ArrayList<>();
            opts.add("▶ Reproducir");
            opts.add(isFavorite(t) ? "♥ Quitar de Favoritos" : "♡ Agregar a Favoritos");
            opts.add("＋ Agregar a una lista…");
            if (detailPlaylist != null) opts.add("✕ Quitar de esta lista (no borra el archivo)");
            opts.add("☑ Seleccionar para eliminar…");
            opts.add("🗑 Eliminar del dispositivo…");
            opts.add("ℹ Detalles");
            AlertDialog menuDlg = new AlertDialog.Builder(this).setTitle(t.title)
                    .setItems(opts.toArray(new String[0]), (d, which) -> {
                        String sel = opts.get(which);
                        if (sel.startsWith("▶")) {
                            queue = new ArrayList<>();
                            queue.add(t); queueIndex = 0;
                            playCurrent(); showNowPlaying();
                        } else if (sel.contains("Favoritos")) {
                            toggleFavorite(t); refreshList();
                        } else if (sel.startsWith("＋")) {
                            addToPlaylistDialog(t);
                        } else if (sel.startsWith("✕")) {
                            detailPlaylist.uris.remove(t.key());
                            savePrefs();
                            detailTracks = resolvePlaylist(detailPlaylist);
                            refreshList();
                            toast("Quitado de «" + detailPlaylist.name + "»");
                        } else if (sel.startsWith("☑")) {
                            enterSelection(t);
                        } else if (sel.startsWith("🗑")) {
                            List<Track> one = new ArrayList<>();
                            one.add(t);
                            confirmDelete(one);
                        } else if (sel.startsWith("ℹ")) {
                            showTrackDetails(t);
                        }
                    }).setNegativeButton("Cancelar", null).create();
            menuDlg.setOnDismissListener(d -> { if (videoMode) scheduleHideVideoControls(); });
            menuDlg.show();
        } catch (Exception e) { toast("No se pudo abrir el menú."); }
    }
    private void showTrackDetails(Track t) {
        String msg = "Título: " + t.title
                + "\nArtista: " + t.artistOrUnknown()
                + "\nÁlbum: " + (t.album == null || t.album.isEmpty() ? "—" : t.album)
                + "\nCarpeta: " + (t.bucket == null || t.bucket.isEmpty() ? "—" : t.bucket)
                + "\nArchivo: " + t.fileName
                + "\nDuración: " + (t.durationMs > 0 ? fmtTime(t.durationMs) : "—")
                + "\nTipo: " + (t.isVideo ? "Video" : "Audio");
        new AlertDialog.Builder(this).setTitle("Detalles").setMessage(msg)
                .setPositiveButton("Cerrar", null).show();
    }
    private void addToPlaylistDialog(Track t) {
        List<String> names = new ArrayList<>();
        for (Playlist p : playlists) names.add(p.name);
        names.add("＋ Nueva lista…");
        new AlertDialog.Builder(this).setTitle("Agregar a una lista")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    if (which == playlists.size()) {
                        createPlaylistDialog(t);
                    } else {
                        Playlist p = playlists.get(which);
                        if (!p.uris.contains(t.key())) {
                            p.uris.add(t.key()); savePrefs();
                            toast("Agregado a «" + p.name + "»");
                        } else toast("Ya está en «" + p.name + "»");
                        refreshList();
                    }
                }).setNegativeButton("Cancelar", null).show();
    }
    private void createPlaylistDialog(Track addAfter) {
        EditText input = new EditText(this);
        input.setHint("Nombre de la lista");
        input.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Nueva lista de reproducción")
                .setView(input)
                .setPositiveButton("Crear", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Mi lista " + (playlists.size() + 1);
                    Playlist p = new Playlist(name);
                    if (addAfter != null) p.uris.add(addAfter.key());
                    playlists.add(p);
                    savePrefs();
                    toast("Lista «" + name + "» creada");
                    refreshList();
                }).setNegativeButton("Cancelar", null).show();
    }
    private void showPlaylistMenu(Playlist p) {
        String[] opts = {"▶ Reproducir lista", "✎ Renombrar", "🗑 Eliminar lista"};
        new AlertDialog.Builder(this).setTitle(p.name)
                .setItems(opts, (d, which) -> {
                    if (which == 0) {
                        List<Track> ts = resolvePlaylist(p);
                        if (ts.isEmpty()) { toast("La lista está vacía."); return; }
                        queue = ts; queueIndex = 0;
                        playCurrent(); showNowPlaying();
                    } else if (which == 1) {
                        EditText input = new EditText(this);
                        input.setText(p.name);
                        input.setSingleLine(true);
                        new AlertDialog.Builder(this).setTitle("Renombrar lista")
                                .setView(input)
                                .setPositiveButton("Guardar", (d2, w) -> {
                                    String n = input.getText().toString().trim();
                                    if (!n.isEmpty()) { p.name = n; savePrefs(); refreshList(); }
                                }).setNegativeButton("Cancelar", null).show();
                    } else {
                        new AlertDialog.Builder(this)
                                .setTitle("¿Eliminar «" + p.name + "»?")
                                .setMessage("Solo se borra la lista, no tus archivos.")
                                .setPositiveButton("Eliminar", (d2, w) -> {
                                    playlists.remove(p); savePrefs(); refreshList();
                                    toast("Lista eliminada");
                                }).setNegativeButton("Cancelar", null).show();
                    }
                }).setNegativeButton("Cancelar", null).show();
    }

    // ---------- Pantalla "Ahora suena" ----------
    private void buildNowUi() {
        videoMode = false; videoControlsVisible = true; videoW = 0; videoH = 0; videoKey = "";
        handler.removeCallbacks(hideVideoControlsRunnable);
        setSystemBarsVisible(true);
        nowIcons.clear();
        nowRoot = new LinearLayout(this);
        nowRoot.setOrientation(LinearLayout.VERTICAL);
        nowRoot.setBackgroundColor(T().bg);
        int pad = dp(18);
        nowRoot.setPadding(pad, dp(10), pad, dp(12));
        nowRoot.setVisibility(View.GONE);

        LinearLayout top = new LinearLayout(this);
        nowTopBar = top;
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        IconView backBtn = new IconView("chevron"); nowIcons.add(backBtn);
        backBtn.setContentDescription("Volver a la lista");
        backBtn.setOnClickListener(v -> hideNowPlaying());
        top.addView(backBtn, lp(dp(48), dp(48), 0));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setGravity(Gravity.CENTER);
        bigTitle = makeText("", 20, T().text, true);
        bigTitle.setGravity(Gravity.CENTER);
        bigTitle.setSingleLine(true);
        bigTitle.setEllipsize(android.text.TextUtils.TruncateAt.MARQUEE);
        bigTitle.setMarqueeRepeatLimit(-1);
        bigTitle.setHorizontallyScrolling(true);
        bigTitle.setSelected(true);
        bigArtist = makeText("", 14, T().sub, false);
        bigArtist.setGravity(Gravity.CENTER);
        bigArtist.setSingleLine(true);
        bigArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titles.addView(bigTitle);
        titles.addView(bigArtist);
        top.addView(titles, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        IconView shareBtn = new IconView("share"); nowIcons.add(shareBtn);
        shareBtn.setContentDescription("Compartir");
        shareBtn.setOnClickListener(v -> shareCurrent());
        top.addView(shareBtn, lp(dp(48), dp(48), 0));
        nowRoot.addView(top);

        artContainer = new FrameLayout(this);
        vinylView = new VinylView(this);
        FrameLayout.LayoutParams vLp = new FrameLayout.LayoutParams(dp(350), dp(350));
        vLp.gravity = Gravity.CENTER;
        artContainer.addView(vinylView, vLp);
        surfaceView = new SurfaceView(this);
        surfaceView.setVisibility(View.GONE);
        surfaceView.setClickable(false);
        surfaceView.setFocusable(false);
        artContainer.addView(surfaceView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder h) {
                surfaceReady = true;
                if (playback != null && currentTrack() != null && currentTrack().isVideo)
                    playback.attachSurface(h.getSurface());
            }
            public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {
                if (videoMode) fitVideoSurface();
            }
            public void surfaceDestroyed(SurfaceHolder h) {
                surfaceReady = false;
                if (playback != null) playback.detachSurface();
            }
        });
        LinearLayout.LayoutParams artLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(368), 0);
        artLp.setMargins(0, dp(2), 0, dp(2));
        nowRoot.addView(artContainer, artLp);

        // Fila de acciones con iconos finos
        LinearLayout actions = new LinearLayout(this);
        nowActions = actions;
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(dp(6), 0, dp(6), 0);
        IconView eqBtn = new IconView("eq"); nowIcons.add(eqBtn);
        eqBtn.setContentDescription("Ecualizador");
        eqBtn.setOnClickListener(v -> { handler.removeCallbacks(hideVideoControlsRunnable); openEqualizer(); });
        abBtn = new IconView("ab"); nowIcons.add(abBtn);
        abBtn.setContentDescription("Repetir fragmento A-B");
        abBtn.setOnClickListener(v -> cycleAB());
        speedBtn = new IconView("speed"); nowIcons.add(speedBtn);
        speedBtn.setLabel("1.0x");
        speedBtn.setContentDescription("Velocidad");
        speedBtn.setOnClickListener(v -> showSpeedDialog());
        favBtn = new IconView("heart"); nowIcons.add(favBtn);
        favBtn.setContentDescription("Favorito");
        favBtn.setOnClickListener(v -> { toggleFavorite(currentTrack()); refreshList(); });
        IconView menuBtn = new IconView("dots"); nowIcons.add(menuBtn);
        menuBtn.setContentDescription("Más opciones");
        menuBtn.setOnClickListener(v -> { handler.removeCallbacks(hideVideoControlsRunnable); Track t = currentTrack(); if (t != null) showTrackMenu(t); });
        for (IconView b : new IconView[]{eqBtn, abBtn, speedBtn, favBtn, menuBtn})
            actions.addView(b, lp(0, dp(54), 1f));
        nowRoot.addView(actions);

        // Progreso fino con punto
        LinearLayout timeRow = new LinearLayout(this);
        nowTimeRow = timeRow;
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        nowTimeCur = makeText("0:00", 13, T().sub, false);
        nowTimeDur = makeText("0:00", 13, T().sub, false);
        nowSeek = new SeekBar(this);
        nowSeek.setPadding(dp(10), 0, dp(10), 0);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Color.argb(70, Color.red(T().sub), Color.green(T().sub), Color.blue(T().sub)));
        trackBg.setCornerRadius(dp(2));
        GradientDrawable trackFg = new GradientDrawable();
        trackFg.setColor(T().accent);
        trackFg.setCornerRadius(dp(2));
        ClipDrawable clip = new ClipDrawable(trackFg, Gravity.LEFT, ClipDrawable.HORIZONTAL);
        LayerDrawable seekBg = new LayerDrawable(new android.graphics.drawable.Drawable[]{trackBg, clip});
        seekBg.setId(0, android.R.id.background);
        seekBg.setId(1, android.R.id.progress);
        seekBg.setLayerHeight(0, dp(3));
        seekBg.setLayerHeight(1, dp(3));
        nowSeek.setProgressDrawable(seekBg);
        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(T().accent);
        thumb.setStroke(dp(2), Color.WHITE);
        thumb.setSize(dp(17), dp(17));
        nowSeek.setThumb(thumb);
        nowSeek.setSplitTrack(false);
        timeRow.addView(nowTimeCur);
        timeRow.addView(nowSeek, lp(0, dp(34), 1f));
        timeRow.addView(nowTimeDur);
        nowRoot.addView(timeRow);
        nowSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && prepared) nowTimeCur.setText(fmtTime(p));
            }
            public void onStartTrackingTouch(SeekBar sb) { seekingNow = true; }
            public void onStopTrackingTouch(SeekBar sb) {
                seekingNow = false;
                if (prepared && playback != null) playback.seekTo(sb.getProgress());
                if (videoMode) scheduleHideVideoControls();
            }
        });

        // Controles: aleatorio, anterior, play circular grande, siguiente, repetir
        LinearLayout controls = new LinearLayout(this);
        nowControls = controls;
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.setPadding(dp(2), dp(2), dp(2), 0);
        nowShuffleBtn = new IconView("shuffle"); nowIcons.add(nowShuffleBtn);
        nowShuffleBtn.setContentDescription("Aleatorio");
        IconView prevBtn = new IconView("prev"); nowIcons.add(prevBtn);
        prevBtn.setContentDescription("Anterior");
        nowPlayBtn = new IconView("play"); nowIcons.add(nowPlayBtn);
        nowPlayBtn.setContentDescription("Reproducir o pausar");
        IconView nextBtn = new IconView("next"); nowIcons.add(nextBtn);
        nextBtn.setContentDescription("Siguiente");
        nowRepeatBtn = new IconView("repeat"); nowIcons.add(nowRepeatBtn);
        nowRepeatBtn.setContentDescription("Repetir");
        controls.addView(nowShuffleBtn, lp(0, dp(58), 1f));
        controls.addView(prevBtn, lp(0, dp(58), 1f));
        LinearLayout.LayoutParams playLp = lp(dp(82), dp(82), 0);
        playLp.setMargins(dp(8), 0, dp(8), 0);
        controls.addView(nowPlayBtn, playLp);
        controls.addView(nextBtn, lp(0, dp(58), 1f));
        controls.addView(nowRepeatBtn, lp(0, dp(58), 1f));
        nowRoot.addView(controls);
        nowShuffleBtn.setOnClickListener(v -> toggleShuffle());
        nowRepeatBtn.setOnClickListener(v -> cycleRepeat());
        prevBtn.setOnClickListener(v -> playPrev());
        nextBtn.setOnClickListener(v -> playNext(false));
        nowPlayBtn.setOnClickListener(v -> togglePlay());

        // REPRODUCIENDO… (abre la cola; por defecto cerrada, vinilo grande)
        LinearLayout queueTab = makePanelTab("queue", "REPRODUCIENDO…");
        nowQueueTab = queueTab; nowIcons.add(queueTabIcon);
        LinearLayout.LayoutParams queueTabLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(44), 0);
        queueTabLp.setMargins(0, dp(10), 0, dp(2));
        nowRoot.addView(queueTab, queueTabLp);
        queueTab.setOnClickListener(v -> {
            nowPanel = nowPanel == 1 ? 2 : 1;
            updatePanelTabs();
        });

        panelArea = new LinearLayout(this);
        panelArea.setOrientation(LinearLayout.VERTICAL);
        queueLabel = makeText("Siguen", 14, T().accent, true);
        queueLabel.setPadding(dp(4), dp(4), 0, dp(2));
        panelArea.addView(queueLabel);
        queueList = new ListView(this);
        queueList.setBackgroundColor(Color.TRANSPARENT);
        queueList.setDividerHeight(0);
        queueAdapter = new ArrayAdapter<Track>(this, 0, upNextTracks) {
            @Override public View getView(int pos, View cv, ViewGroup parent) {
                LinearLayout row; TextView t1, t2;
                if (cv instanceof LinearLayout && cv.getTag() instanceof Object[]) {
                    row = (LinearLayout) cv;
                    Object[] tags = (Object[]) row.getTag();
                    t1 = (TextView) tags[0]; t2 = (TextView) tags[1];
                } else {
                    row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
                    row.setPadding(dp(8), dp(6), dp(8), dp(6));
                    t1 = makeText("", 15, T().text, false);
                    t1.setSingleLine(true);
                    t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    t2 = makeText("", 12, T().sub, false);
                    t2.setSingleLine(true);
                    row.addView(t1); row.addView(t2);
                    row.setTag(new Object[]{t1, t2});
                }
                Track t = getItem(pos);
                if (t == null) return row;
                t1.setText((pos + 1) + ".  " + t.title);
                t1.setTextColor(videoMode ? Color.WHITE : T().text);
                t2.setText(t.displaySub());
                t2.setTextColor(videoMode ? Color.rgb(200, 210, 220) : T().sub);
                return row;
            }
        };
        queueList.setAdapter(queueAdapter);
        queueList.setOnItemClickListener((p, v, pos, id) -> {
            try {
                if (pos < 0 || pos >= upNextIndices.size()) return;
                int idx = upNextIndices.get(pos);
                if (idx < 0 || idx >= queue.size()) return;
                queueIndex = idx;
                playCurrent();
            } catch (Exception e) { toast("No se pudo reproducir: " + safeMsg(e)); }
        });
        panelArea.addView(queueList, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        nowRoot.addView(panelArea, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Raíz de video a pantalla completa: fondo negro, video centrado por
        // proporción y controles transparentes encima que se guardan solos.
        videoRoot = new FrameLayout(this);
        videoRoot.setBackgroundColor(Color.BLACK);
        videoRoot.setVisibility(View.GONE);
        videoRoot.setClickable(true);
        videoRoot.setOnClickListener(v -> {
            if (!videoMode || !nowVisible) return;
            if (videoControlsVisible) hideVideoControls(true);
            else showVideoControls();
        });
        videoRoot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> {
            if (videoMode && (r - l != orr - ol || b - t != ob - ot)) fitVideoSurface();
        });
        videoOverlay = new LinearLayout(this);
        videoOverlay.setOrientation(LinearLayout.VERTICAL);
        videoOverlay.setPadding(dp(18), dp(10), dp(18), dp(12));
        GradientDrawable scrim = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{Color.argb(165, 0, 0, 0), Color.TRANSPARENT,
                        Color.TRANSPARENT, Color.argb(180, 0, 0, 0)});
        if (Build.VERSION.SDK_INT >= 29)
            scrim.setColors(new int[]{Color.argb(165, 0, 0, 0), Color.TRANSPARENT,
                    Color.TRANSPARENT, Color.argb(180, 0, 0, 0)},
                    new float[]{0f, 0.22f, 0.55f, 1f});
        videoOverlay.setBackground(scrim);
        videoSpacer = new View(this);
        videoSpacer.setClickable(false);
        updatePanelTabs();
        adjustNowLayout();
    }
    private LinearLayout makePanelTab(String iconKind, String label) {
        LinearLayout tab = new LinearLayout(this);
        tab.setOrientation(LinearLayout.HORIZONTAL);
        tab.setGravity(Gravity.CENTER);
        tab.setFocusable(false);
        tab.setClickable(true);
        IconView icon = new IconView(iconKind);
        icon.setClickable(false);
        TextView text = makeText(label, 14, T().sub, true);
        text.setLetterSpacing(0.04f);
        tab.addView(icon, lp(dp(34), dp(34), 0));
        tab.addView(text);
        queueTabIcon = icon; queueTabLabel = text;
        return tab;
    }
    private void updatePanelTabs() {
        if (queueTabLabel != null) queueTabLabel.setTextColor(nowPanel == 1 ? T().accent
                : (videoMode ? Color.rgb(210, 218, 226) : T().sub));
        if (queueTabIcon != null) queueTabIcon.setActive(nowPanel == 1);
        if (panelArea != null) panelArea.setVisibility(nowPanel == 2 ? View.GONE : View.VISIBLE);
        if (queueList != null) queueList.setVisibility(nowPanel == 1 ? View.VISIBLE : View.GONE);
        if (queueLabel != null) queueLabel.setVisibility(nowPanel == 1 ? View.VISIBLE : View.GONE);
        adjustNowLayout();
        if (videoMode) {
            adjustVideoPanelHeight();
            if (nowPanel == 1) handler.removeCallbacks(hideVideoControlsRunnable);
            else scheduleHideVideoControls();
        }
    }

    private void adjustNowLayout() {
        if (artContainer == null || vinylView == null) return;
        boolean landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        float density = getResources().getDisplayMetrics().density;
        int screenH = (int) (getResources().getDisplayMetrics().heightPixels / density);
        int screenW = (int) (getResources().getDisplayMetrics().widthPixels / density);
        int artH, disc;
        if (landscape) { artH = dp(170); disc = dp(160); }
        else if (nowPanel == 2) {
            disc = dp(Math.min(screenW - 24, (int) (screenH * 0.44f)));
            artH = disc + dp(34);
        } else {
            disc = dp(Math.min(screenW - 90, (int) (screenH * 0.30f)));
            artH = disc + dp(34);
        }
        ViewGroup.LayoutParams alp = artContainer.getLayoutParams();
        if (alp != null) { alp.height = artH; artContainer.setLayoutParams(alp); }
        FrameLayout.LayoutParams vLp = new FrameLayout.LayoutParams(disc + dp(30), disc + dp(30));
        vLp.gravity = Gravity.CENTER;
        vinylView.setLayoutParams(vLp);
    }

    // ---------- Video a pantalla completa (v1.6) ----------
    // Los mismos controles de "Ahora suena" se mueven a una capa transparente
    // sobre el video; al volver a música regresan a su sitio exacto.
    private void enterVideoMode() {
        if (videoMode || videoRoot == null || nowRoot == null) return;
        videoMode = true;
        try {
            nowRoot.removeView(nowTopBar);
            nowRoot.removeView(nowActions);
            nowRoot.removeView(nowTimeRow);
            nowRoot.removeView(nowControls);
            nowRoot.removeView(nowQueueTab);
            nowRoot.removeView(panelArea);
            artContainer.removeView(surfaceView);
            videoRoot.removeAllViews();
            surfaceView.setVisibility(View.VISIBLE);
            videoRoot.addView(surfaceView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER));
            videoOverlay.removeAllViews();
            videoOverlay.addView(nowTopBar, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            videoOverlay.addView(videoSpacer, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            videoOverlay.addView(nowActions, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            videoOverlay.addView(nowTimeRow, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            videoOverlay.addView(nowControls, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            LinearLayout.LayoutParams qtLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(44), 0);
            qtLp.setMargins(0, dp(6), 0, dp(2));
            videoOverlay.addView(nowQueueTab, qtLp);
            videoOverlay.addView(panelArea, lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(240), 0));
            videoRoot.addView(videoOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            panelArea.setBackground(roundBg(Color.argb(150, 0, 0, 0), 12));
            setNowControlsWhite(true);
            nowRoot.setVisibility(View.GONE);
            videoRoot.setVisibility(View.VISIBLE);
            adjustVideoPanelHeight();
            fitVideoSurface();
            showVideoControls();
            if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
        } catch (Exception ignored) {}
    }
    private void exitVideoMode() {
        if (!videoMode) return;
        videoMode = false;
        handler.removeCallbacks(hideVideoControlsRunnable);
        try {
            videoOverlay.animate().cancel();
            videoOverlay.setAlpha(1f);
            videoOverlay.setVisibility(View.VISIBLE);
            videoControlsVisible = true;
            videoOverlay.removeAllViews();
            videoRoot.removeAllViews();
            videoRoot.setVisibility(View.GONE);
            // Regresar cada pieza a su lugar original en la pantalla de música.
            nowRoot.addView(nowTopBar, 0, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            nowRoot.addView(nowActions, 2, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            nowRoot.addView(nowTimeRow, 3, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            nowRoot.addView(nowControls, 4, lp(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 0));
            LinearLayout.LayoutParams qtLp = lp(ViewGroup.LayoutParams.MATCH_PARENT, dp(44), 0);
            qtLp.setMargins(0, dp(10), 0, dp(2));
            nowRoot.addView(nowQueueTab, 5, qtLp);
            nowRoot.addView(panelArea, 6, lp(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            panelArea.setBackgroundColor(Color.TRANSPARENT);
            if (nowActions != null) nowActions.setVisibility(View.VISIBLE);
            surfaceView.setVisibility(View.GONE);
            artContainer.addView(surfaceView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            setNowControlsWhite(false);
            setSystemBarsVisible(true);
            if (nowVisible) nowRoot.setVisibility(View.VISIBLE);
            adjustNowLayout();
            if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
        } catch (Exception ignored) {}
    }
    private void setNowControlsWhite(boolean white) {
        for (IconView icon : nowIcons) icon.setForceWhite(white);
        int main = white ? Color.WHITE : T().text;
        int sub = white ? Color.rgb(210, 218, 226) : T().sub;
        if (bigTitle != null) bigTitle.setTextColor(main);
        if (bigArtist != null) bigArtist.setTextColor(sub);
        if (nowTimeCur != null) nowTimeCur.setTextColor(sub);
        if (nowTimeDur != null) nowTimeDur.setTextColor(sub);
        if (queueLabel != null) queueLabel.setTextColor(white ? Color.WHITE : T().accent);
        updatePanelTabs();
    }
    /** Ajusta el video a toda la pantalla respetando su proporción (sin deformar). */
    private void fitVideoSurface() {
        if (!videoMode || videoRoot == null || surfaceView == null) return;
        try {
            if (prepared && player != null) {
                int w = player.getVideoWidth(), h = player.getVideoHeight();
                if (w > 0 && h > 0) { videoW = w; videoH = h; }
            }
            int rootW = videoRoot.getWidth(), rootH = videoRoot.getHeight();
            if (rootW <= 0 || rootH <= 0) { videoRoot.post(this::fitVideoSurface); return; }
            int vw = rootW, vh = rootH;
            if (videoW > 0 && videoH > 0) {
                float scale = Math.min((float) rootW / videoW, (float) rootH / videoH);
                vw = Math.max(1, Math.round(videoW * scale));
                vh = Math.max(1, Math.round(videoH * scale));
            }
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) surfaceView.getLayoutParams();
            if (lp == null || lp.width != vw || lp.height != vh) {
                surfaceView.setLayoutParams(new FrameLayout.LayoutParams(vw, vh, Gravity.CENTER));
            }
        } catch (Exception ignored) {}
    }
    private void adjustVideoPanelHeight() {
        if (!videoMode || panelArea == null) return;
        try {
            boolean landscape = getResources().getConfiguration().orientation
                    == Configuration.ORIENTATION_LANDSCAPE;
            ViewGroup.LayoutParams lp = panelArea.getLayoutParams();
            if (lp != null) { lp.height = dp(landscape ? 110 : 240); panelArea.setLayoutParams(lp); }
            // En horizontal con la cola abierta, la fila de acciones cede su
            // espacio para que nada se salga de la pantalla.
            if (nowActions != null)
                nowActions.setVisibility(landscape && nowPanel == 1 ? View.GONE : View.VISIBLE);
        } catch (Exception ignored) {}
    }
    private void showVideoControls() {
        if (!videoMode) return;
        videoControlsVisible = true;
        try {
            videoOverlay.animate().cancel();
            videoOverlay.setVisibility(View.VISIBLE);
            videoOverlay.animate().alpha(1f).setDuration(180).start();
            setSystemBarsVisible(true);
        } catch (Exception ignored) {}
        scheduleHideVideoControls();
    }
    private void autoHideVideoControls() {
        // No guardar mientras se arrastra el progreso, la cola está abierta o está en pausa.
        if (seekingNow || nowPanel == 1 || !isPlayingSafe()) return;
        hideVideoControls(true);
    }
    private void hideVideoControls(boolean animate) {
        if (!videoMode) return;
        handler.removeCallbacks(hideVideoControlsRunnable);
        videoControlsVisible = false;
        try {
            if (animate) {
                videoOverlay.animate().cancel();
                videoOverlay.animate().alpha(0f).setDuration(250)
                        .withEndAction(() -> {
                            if (!videoControlsVisible) videoOverlay.setVisibility(View.INVISIBLE);
                        }).start();
            } else {
                videoOverlay.setAlpha(0f);
                videoOverlay.setVisibility(View.INVISIBLE);
            }
            setSystemBarsVisible(false);
        } catch (Exception ignored) {}
    }
    /** Se guardan solos a los 3 s solo si el video se está reproduciendo y la cola está cerrada. */
    private void scheduleHideVideoControls() {
        handler.removeCallbacks(hideVideoControlsRunnable);
        if (!videoMode || !nowVisible || !videoControlsVisible) return;
        if (nowPanel == 1 || seekingNow) return;
        if (!isPlayingSafe()) return; // en pausa, los controles se quedan
        handler.postDelayed(hideVideoControlsRunnable, 3000);
    }
    private void setSystemBarsVisible(boolean visible) {
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                WindowInsetsController c = getWindow().getInsetsController();
                if (c == null) return;
                if (visible) c.show(WindowInsets.Type.systemBars());
                else {
                    c.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                    c.hide(WindowInsets.Type.systemBars());
                }
            } else {
                int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
                if (!visible) flags |= View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY;
                getWindow().getDecorView().setSystemUiVisibility(flags);
            }
        } catch (Exception ignored) {}
    }
    private void showNowPlaying() {
        try {
            if (currentTrack() == null || nowRoot == null) return;
            nowVisible = true;
            nowRoot.setVisibility(View.VISIBLE);
            adjustNowLayout();
            updateNowPlaying(); // entra a video pantalla completa si la pista es video
        } catch (Exception e) { toast("No se pudo abrir la pantalla de reproducción."); }
    }
    private void hideNowPlaying() {
        try {
            exitVideoMode();
            nowVisible = false;
            if (nowRoot != null) nowRoot.setVisibility(View.GONE);
            if (vinylView != null) vinylView.setSpinning(false);
            refreshList();
            updateMiniBar();
        } catch (Exception ignored) {}
    }
    private int blend(int a, int b, float f) {
        return Color.rgb(
            (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * f),
            (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * f),
            (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * f));
    }
    private void applyNowGradient() {
        try {
            boolean light = themeIndex == THEMES.length - 1;
            int dom = dominantColor != 0 ? dominantColor : T().surface2;
            int top, mid;
            if (light) {
                top = blend(dom, Color.WHITE, 0.72f);
                mid = blend(dom, T().bg, 0.82f);
            } else {
                top = blend(dom, T().bg, 0.18f);
                mid = blend(dom, T().bg, 0.62f);
            }
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{top, mid, T().bg, T().bg});
            GradientDrawable vignette = new GradientDrawable();
            vignette.setShape(GradientDrawable.RECTANGLE);
            vignette.setGradientType(GradientDrawable.RADIAL_GRADIENT);
            vignette.setGradientRadius(dp(420));
            vignette.setGradientCenter(0.5f, 0.38f);
            int edge = light ? Color.argb(28, 20, 32, 43) : Color.argb(110, 0, 0, 0);
            vignette.setColors(new int[]{Color.TRANSPARENT, Color.TRANSPARENT, edge});
            nowRoot.setBackground(new LayerDrawable(new android.graphics.drawable.Drawable[]{g, vignette}));
        } catch (Exception ignored) {}
    }
    private void updateNowPlaying() {
        Track t = currentTrack();
        if (t == null || nowRoot == null) return;
        try {
            bigTitle.setText(t.title);
            StringBuilder sb = new StringBuilder(t.artistOrUnknown());
            if (t.album != null && !t.album.isEmpty() && !"<unknown>".equals(t.album))
                sb.append("  •  ").append(t.album);
            bigArtist.setText(sb.toString());
            if (t.isVideo) {
                vinylView.setVisibility(View.GONE);
                vinylView.setSpinning(false);
                if (!t.key().equals(videoKey)) { videoKey = t.key(); videoW = 0; videoH = 0; }
                if (nowVisible) enterVideoMode();
                surfaceView.setVisibility(View.VISIBLE);
                if (videoMode) fitVideoSurface();
                dominantColor = 0;
                applyNowGradient();
            } else {
                exitVideoMode();
                videoKey = "";
                surfaceView.setVisibility(View.GONE);
                vinylView.setVisibility(View.VISIBLE);
                loadArtwork(t);
            }
            int dur = 0;
            try { if (prepared && player != null) dur = player.getDuration(); } catch (Exception ignored) {}
            if (dur <= 0 && t.durationMs > 0) dur = (int) Math.min(t.durationMs, Integer.MAX_VALUE);
            nowSeek.setMax(Math.max(dur, 0));
            nowTimeDur.setText(fmtTime(Math.max(dur, 0)));
            upNextTracks.clear(); upNextIndices.clear();
            for (int i = queueIndex + 1; i < queue.size(); i++) {
                upNextTracks.add(queue.get(i)); upNextIndices.add(i);
            }
            if (repeatMode == 1)
                for (int i = 0; i < queueIndex && i < queue.size(); i++) {
                    upNextTracks.add(queue.get(i)); upNextIndices.add(i);
                }
            queueLabel.setText(upNextTracks.isEmpty() ? "No hay más pistas en la cola"
                    : (shuffle ? "Siguen en la lista (aleatorio activo)" : "Siguen"));
            if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
            syncPlaybackUi();
        } catch (Exception ignored) {}
    }
    private int dominantOf(Bitmap bmp) {
        try {
            Bitmap small = Bitmap.createScaledBitmap(bmp, 24, 24, true);
            long r = 0, g = 0, b = 0; int n = 0;
            for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
                int c = small.getPixel(x, y);
                r += Color.red(c); g += Color.green(c); b += Color.blue(c); n++;
            }
            if (small != bmp) small.recycle();
            float f = 0.85f;
            return Color.rgb((int) (r / n * f), (int) (g / n * f), (int) (b / n * f));
        } catch (Exception e) { return 0; }
    }
    private void loadArtwork(final Track t) {
        final String key = "big:" + t.key();
        artworkKey = key;
        Bitmap cached = thumbCache.get(key);
        if (cached != null) {
            vinylView.setArtwork(cached);
            dominantColor = dominantOf(cached);
            applyNowGradient();
            return;
        }
        vinylView.setArtwork(null);
        dominantColor = 0;
        applyNowGradient();
        if (Build.VERSION.SDK_INT < 29) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try { bmp = getContentResolver().loadThumbnail(t.uri, new Size(dp(600), dp(600)), null); }
            catch (Exception ignored) {}
            if (bmp != null) {
                final Bitmap fb = bmp;
                runOnUiThread(() -> {
                    if (thumbCache.size() > 300) thumbCache.clear();
                    thumbCache.put(key, fb);
                    if (key.equals(artworkKey) && vinylView != null) {
                        vinylView.setArtwork(fb);
                        dominantColor = dominantOf(fb);
                        applyNowGradient();
                    }
                });
            }
        }).start();
    }
    private void loadThumb(final Track t, final ImageView cover) {
        final String key = "t:" + t.key();
        cover.setTag(key);
        Bitmap cached = thumbCache.get(key);
        if (cached != null) { cover.setImageBitmap(cached); return; }
        cover.setImageBitmap(null);
        if (Build.VERSION.SDK_INT < 29) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try { bmp = getContentResolver().loadThumbnail(t.uri, new Size(dp(120), dp(120)), null); }
            catch (Exception ignored) {}
            if (bmp != null) {
                final Bitmap fb = bmp;
                runOnUiThread(() -> {
                    if (thumbCache.size() > 300) thumbCache.clear();
                    thumbCache.put(key, fb);
                    if (key.equals(cover.getTag())) cover.setImageBitmap(fb);
                });
            }
        }).start();
    }

    // ---------- Acciones de Ahora suena ----------
    private void shareCurrent() {
        Track t = currentTrack();
        if (t == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, "Estoy escuchando «" + t.title + "» de "
                    + t.artistOrUnknown() + " en OctaPlayer 🎵");
            startActivity(Intent.createChooser(i, "Compartir"));
        } catch (Exception e) { toast("No se pudo compartir."); }
    }
    private void openEqualizer() {
        try {
            if (player == null) { toast("Reproduce algo primero."); return; }
            Intent i = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
            i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
            i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, player.getAudioSessionId());
            i.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
            startActivityForResult(i, 77);
        } catch (Exception e) {
            toast("Este dispositivo no tiene ecualizador del sistema disponible.");
        }
    }
    private void cycleAB() {
        try {
            if (!prepared || player == null) { toast("Reproduce algo primero."); return; }
            int pos = player.getCurrentPosition();
            if (abA < 0) {
                abA = pos; abB = -1;
                if (playback != null) playback.setAB(abA, abB);
                toast("Punto A marcado en " + fmtTime(abA) + ". Toca A⇄B otra vez para marcar el B.");
            } else if (abB < 0) {
                if (pos <= abA + 500) { toast("El punto B debe ir después del A."); return; }
                abB = pos;
                if (playback != null) playback.setAB(abA, abB);
                toast("Repitiendo fragmento " + fmtTime(abA) + " – " + fmtTime(abB) + ". Toca otra vez para quitarlo.");
            } else {
                abA = -1; abB = -1;
                if (playback != null) playback.setAB(-1, -1);
                toast("Repetición A-B desactivada");
            }
            syncPlaybackUi();
        } catch (Exception e) { toast("No se pudo marcar el fragmento."); }
    }
    private void showSpeedDialog() {
        final float[] speeds = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};
        String[] labels = {"0.5x", "0.75x", "1.0x (normal)", "1.25x", "1.5x", "2.0x"};
        int sel = 2;
        for (int i = 0; i < speeds.length; i++) if (speeds[i] == speed) sel = i;
        handler.removeCallbacks(hideVideoControlsRunnable);
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Velocidad de reproducción")
                .setSingleChoiceItems(labels, sel, (d, which) -> {
                    d.dismiss();
                    applySpeed(speeds[which]);
                }).setNegativeButton("Cancelar", null).create();
        dlg.setOnDismissListener(d -> { if (videoMode) scheduleHideVideoControls(); });
        dlg.show();
    }
    private void applySpeed(float s) {
        speed = s;
        boolean ok = playback == null || playback.setSpeed(s);
        if (ok) toast("Velocidad " + s + "x");
        else {
            toast("Este archivo no admite cambiar la velocidad.");
            speed = 1f;
        }
        syncPlaybackUi();
    }
    // ---------- Biblioteca (MediaStore) ----------
    private void loadLibrary() {
        if (loading) return;
        loading = true;
        hidePermPanel();
        if (statusText != null) statusText.setText("Cargando tu biblioteca…");
        final boolean wantAudio = canReadAudio();
        final boolean wantVideo = canReadVideo();
        new Thread(() -> {
            List<Track> music = new ArrayList<>(), video = new ArrayList<>();
            String error = null;
            try { if (wantAudio) music = queryMedia(false); }
            catch (Exception e) { error = "música: " + safeMsg(e); }
            try { if (wantVideo) video = queryMedia(true); }
            catch (Exception e) { error = (error == null ? "" : error + " · ") + "video: " + safeMsg(e); }
            final List<Track> fMusic = music, fVideo = video;
            final String fError = error;
            runOnUiThread(() -> {
                loading = false;
                musicTracks.clear(); musicTracks.addAll(fMusic);
                videoTracks.clear(); videoTracks.addAll(fVideo);
                if (detailPlaylist != null) detailTracks = resolvePlaylist(detailPlaylist);
                else if (detailFavorites) detailTracks = favoriteTracks();
                if (!wantAudio && !wantVideo)
                    showPermPanel("OctaPlayer necesita permiso para leer la música y los videos de tu dispositivo.");
                else if (!wantAudio)
                    showPermPanel("Falta el permiso de música: solo puedo mostrarte los videos. Toca «Pedir permiso» para concederlo.");
                else if (!wantVideo)
                    showPermPanel("Falta el permiso de video: solo puedo mostrarte la música. Toca «Pedir permiso» para concederlo.");
                else if (partialVideoOnly())
                    showPermPanel("Diste acceso limitado a videos: solo aparecen los que elegiste. Si quieres verlos todos, concede acceso completo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
                refreshList();
                if (fError != null && statusText != null)
                    statusText.setText("Hubo un problema leyendo parte de tu biblioteca (" + fError + ").");
            });
        }).start();
    }
    private List<Track> queryMedia(boolean video) {
        List<Track> out = new ArrayList<>();
        Uri collection = video ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        List<String> proj = new ArrayList<>();
        proj.add(MediaStore.MediaColumns._ID);
        proj.add(MediaStore.MediaColumns.TITLE);
        proj.add(MediaStore.MediaColumns.DISPLAY_NAME);
        proj.add("duration");
        proj.add("artist");
        proj.add("album");
        proj.add(MediaStore.MediaColumns.DATE_ADDED);
        if (Build.VERSION.SDK_INT >= 29) proj.add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME);
        else proj.add(MediaStore.MediaColumns.DATA);
        String[] projection = proj.toArray(new String[0]);
        Cursor c = null;
        try {
            c = getContentResolver().query(collection, projection, null, null,
                    MediaStore.MediaColumns.TITLE + " COLLATE NOCASE ASC");
            if (c == null) return out;
            int iId = c.getColumnIndex(projection[0]);
            int iTitle = c.getColumnIndex(projection[1]);
            int iName = c.getColumnIndex(projection[2]);
            int iDur = c.getColumnIndex(projection[3]);
            int iArtist = c.getColumnIndex(projection[4]);
            int iAlbum = c.getColumnIndex(projection[5]);
            int iDate = c.getColumnIndex(projection[6]);
            int iBucket = c.getColumnIndex(projection[7]);
            while (c.moveToNext()) {
                try {
                    if (iId < 0 || c.isNull(iId)) continue;
                    long id = c.getLong(iId);
                    Track t = new Track(id, ContentUris.withAppendedId(collection, id), video);
                    t.fileName = iName >= 0 && !c.isNull(iName) ? c.getString(iName) : "";
                    String title = iTitle >= 0 && !c.isNull(iTitle) ? c.getString(iTitle) : null;
                    t.title = (title != null && !title.trim().isEmpty()) ? title.trim() : stripExt(t.fileName);
                    if (t.title.isEmpty()) t.title = "Sin título";
                    t.artist = iArtist >= 0 && !c.isNull(iArtist) ? c.getString(iArtist) : "";
                    t.album = iAlbum >= 0 && !c.isNull(iAlbum) ? c.getString(iAlbum) : "";
                    t.durationMs = iDur >= 0 && !c.isNull(iDur) ? c.getLong(iDur) : -1;
                    t.dateAdded = iDate >= 0 && !c.isNull(iDate) ? c.getLong(iDate) : 0;
                    if (iBucket >= 0 && !c.isNull(iBucket)) {
                        String b = c.getString(iBucket);
                        if (Build.VERSION.SDK_INT < 29 && b != null) {
                            int slash = b.lastIndexOf('/');
                            int slash2 = slash > 0 ? b.lastIndexOf('/', slash - 1) : -1;
                            b = slash > 0 ? b.substring(slash2 + 1, slash) : "";
                        }
                        t.bucket = b == null ? "" : b;
                    }
                    out.add(t);
                } catch (Exception ignored) {}
            }
        } finally {
            if (c != null) try { c.close(); } catch (Exception ignored) {}
        }
        return out;
    }
    private void handleViewIntent(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            Uri u = intent.getData();
            String type = null;
            try { type = getContentResolver().getType(u); } catch (Exception ignored) {}
            if (type == null) type = intent.getType();
            Track t = new Track(-1, u, type != null && type.startsWith("video/"));
            t.title = "Archivo abierto";
            t.fileName = u.getLastPathSegment() == null ? "" : u.getLastPathSegment();
            queue = new ArrayList<>();
            queue.add(t);
            queueIndex = 0;
            handler.post(() -> { playCurrent(); showNowPlaying(); });
        }
    }

    // ---------- Reproductor (dueño: PlaybackService) ----------
    private Track currentTrack() {
        return (queueIndex >= 0 && queueIndex < queue.size()) ? queue.get(queueIndex) : null;
    }
    private void playCurrent() {
        Track t = currentTrack();
        if (t == null) return;
        try {
            askNotificationPermissionOnce();
            prepared = false;
            abA = -1; abB = -1;
            if (t.isVideo) {
                if (vinylView != null) { vinylView.setVisibility(View.GONE); vinylView.setSpinning(false); }
                surfaceView.setVisibility(View.VISIBLE);
            } else {
                surfaceView.setVisibility(View.GONE);
                if (vinylView != null) vinylView.setVisibility(View.VISIBLE);
            }
            if (nowPlayBtn != null) nowPlayBtn.setKind("loading");
            if (miniPlayBtn != null) miniPlayBtn.setText("⏳");
            if (nowSeek != null) nowSeek.setProgress(0);
            if (nowTimeCur != null) nowTimeCur.setText("0:00");
            if (playback == null) {
                ensurePlaybackService();
                // El enlace es asíncrono: reintenta en cuanto conecte.
                handler.postDelayed(() -> { if (playback != null) playCurrent(); }, 350);
                return;
            }
            playback.playQueue(queue, queueIndex, shuffle, repeatMode, speed);
            player = playback.player;
            if (t.isVideo && surfaceReady && nowVisible && surfaceHolder != null)
                playback.attachSurface(surfaceHolder.getSurface());
            updateMiniBar();
            if (adapter != null) adapter.notifyDataSetChanged();
            if (nowVisible) updateNowPlaying();
            syncPlaybackUi();
            handler.removeCallbacks(ticker);
            handler.post(ticker);
        } catch (Exception e) {
            prepared = false;
            if (vinylView != null) vinylView.setSpinning(false);
            toast("Error al abrir el archivo: " + safeMsg(e));
            syncPlaybackUi();
        }
    }
    private void togglePlay() {
        try {
            if (currentTrack() == null) {
                List<Track> source = currentTrackSource();
                if (!source.isEmpty()) {
                    queue = new ArrayList<>(source);
                    queueIndex = 0;
                    playCurrent(); showNowPlaying();
                } else toast("No hay nada para reproducir en este apartado.");
                return;
            }
            askNotificationPermissionOnce();
            if (playback == null) { ensurePlaybackService(); handler.postDelayed(this::togglePlay, 350); return; }
            playback.toggle();
            syncFromService();
        } catch (Exception e) { toast("No se pudo reproducir: " + safeMsg(e)); }
    }
    private void playNext(boolean auto) {
        if (playback != null) { playback.playNext(auto); syncFromService(); }
    }
    private void playPrev() {
        if (playback != null) { playback.playPrev(); syncFromService(); }
    }
    private void toggleShuffle() {
        shuffle = !shuffle;
        if (playback != null) playback.setShuffle(shuffle);
        syncPlaybackUi();
        toast(shuffle ? "Aleatorio activado" : "Aleatorio desactivado");
        if (nowVisible) updateNowPlaying();
    }
    private void cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
        if (playback != null) playback.setRepeatMode(repeatMode);
        syncPlaybackUi();
        toast(repeatMode == 0 ? "Repetir: no" : repeatMode == 1 ? "Repetir: todas" : "Repetir: una");
        if (nowVisible) updateNowPlaying();
    }
    private boolean isPlayingSafe() {
        try { return prepared && player != null && player.isPlaying(); }
        catch (Exception e) { return false; }
    }
    private void syncPlaybackUi() {
        try {
            boolean playing = isPlayingSafe();
            String icon = playing ? "⏸" : "▶";
            // Si ya preparó, el icono manda aunque siga el ⏳ de carga.
            if (miniPlayBtn != null && (prepared || !"⏳".equals(miniPlayBtn.getText().toString())))
                miniPlayBtn.setText(icon);
            if (nowPlayBtn != null && (prepared || !"loading".equals(nowPlayBtn.kind)))
                nowPlayBtn.setKind(playing ? "pause" : "play");
            if (nowShuffleBtn != null) nowShuffleBtn.setActive(shuffle);
            if (nowRepeatBtn != null) {
                nowRepeatBtn.setBadge(repeatMode == 2 ? "1" : "");
                nowRepeatBtn.setActive(repeatMode != 0);
            }
            if (favBtn != null) {
                boolean fav = isFavorite(currentTrack());
                favBtn.setFilled(fav);
                favBtn.setActive(fav);
            }
            if (abBtn != null) abBtn.setActive(abA >= 0);
            if (speedBtn != null) {
                speedBtn.setLabel(speed == 1f ? "1.0x" : speed + "x");
                speedBtn.setActive(speed != 1f);
            }
            if (vinylView != null) {
                boolean spin = playing && nowVisible && currentTrack() != null && !currentTrack().isVideo;
                vinylView.setSpinning(spin);
            }
            if (videoMode && nowVisible) {
                if (!playing && prepared && !videoControlsVisible) showVideoControls();
                else scheduleHideVideoControls();
            }
        } catch (Exception ignored) {}
    }
    private void updateProgress() {
        if (prepared && player != null) {
            try {
                int pos = player.getCurrentPosition();
                int dur = player.getDuration();
                if (miniProgress != null && dur > 0)
                    miniProgress.setProgress((int) (pos * 1000L / dur));
                if (nowVisible && !seekingNow && nowSeek != null) {
                    if (nowSeek.getMax() != dur && dur > 0) {
                        nowSeek.setMax(dur);
                        nowTimeDur.setText(fmtTime(dur));
                    }
                    nowSeek.setProgress(pos);
                    nowTimeCur.setText(fmtTime(pos));
                }
                if (videoMode && nowVisible) {
                    int w = player.getVideoWidth(), h = player.getVideoHeight();
                    if (w > 0 && h > 0 && (w != videoW || h != videoH)) fitVideoSurface();
                }
                // Mantener el icono correcto si algo cambió fuera de la UI
                if (miniPlayBtn != null && "⏳".equals(miniPlayBtn.getText().toString()))
                    syncPlaybackUi();
            } catch (Exception ignored) {}
        }
    }
}
