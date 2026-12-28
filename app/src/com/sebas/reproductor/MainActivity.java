package com.sebas.reproductor;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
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
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

public class MainActivity extends Activity {

    private static final int REQ_PERMS = 2001;

    static class Track {
        long id;
        Uri uri;
        String title;
        String artist;
        String album;
        String fileName;
        long durationMs = -1;
        boolean isVideo;
        Track(long id, Uri uri, boolean isVideo) {
            this.id = id;
            this.uri = uri;
            this.isVideo = isVideo;
            this.title = "";
            this.artist = "";
            this.album = "";
            this.fileName = "";
        }
        String displaySub() {
            StringBuilder sb = new StringBuilder();
            if (artist != null && !artist.isEmpty() && !"<unknown>".equals(artist)) sb.append(artist);
            if (album != null && !album.isEmpty() && !"<unknown>".equals(album)) {
                if (sb.length() > 0) sb.append("  •  ");
                sb.append(album);
            }
            if (durationMs > 0) {
                if (sb.length() > 0) sb.append("  •  ");
                sb.append(fmtTime(durationMs));
            }
            if (sb.length() == 0 && fileName != null) sb.append(fileName);
            return sb.toString();
        }
    }


    /** Disco de vinilo que gira mientras suena la pista. */
    static class VinylView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap artwork;
        private float angle = 0f;
        private boolean spinning = false;

        VinylView(android.content.Context ctx) { super(ctx); }

        void setArtwork(Bitmap bmp) {
            artwork = bmp;
            invalidate();
        }
        void setSpinning(boolean on) {
            if (spinning == on) return;
            spinning = on;
            if (on) postInvalidate();
        }
        boolean isSpinning() { return spinning; }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float r = Math.min(cx, cy) - 6f;
            if (r <= 10) return;
            canvas.save();
            canvas.rotate(angle, cx, cy);
            // Cuerpo del vinilo
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.parseColor("#101418"));
            canvas.drawCircle(cx, cy, r, paint);
            // Surcos
            paint.setStyle(Paint.Style.STROKE);
            for (float gr = r * 0.97f; gr > r * 0.42f; gr -= r * 0.045f) {
                paint.setColor(Color.argb(38, 255, 255, 255));
                paint.setStrokeWidth(1.4f);
                canvas.drawCircle(cx, cy, gr, paint);
            }
            // Borde
            paint.setColor(Color.parseColor("#2A3542"));
            paint.setStrokeWidth(3f);
            canvas.drawCircle(cx, cy, r - 1.5f, paint);
            // Etiqueta central
            float lr = r * 0.38f;
            if (artwork != null && !artwork.isRecycled()) {
                canvas.save();
                Path clip = new Path();
                clip.addCircle(cx, cy, lr, Path.Direction.CW);
                canvas.clipPath(clip);
                float scale = Math.max((lr * 2) / artwork.getWidth(), (lr * 2) / artwork.getHeight());
                float w = artwork.getWidth() * scale;
                float h = artwork.getHeight() * scale;
                RectF dst = new RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawBitmap(artwork, null, dst, paint);
                canvas.restore();
            } else {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.parseColor("#151C24"));
                canvas.drawCircle(cx, cy, lr, paint);
                // Octagrama de OctaPlayer
                Path star = new Path();
                for (int i = 0; i < 16; i++) {
                    double a = Math.PI / 8 * i - Math.PI / 2;
                    float rad = (i % 2 == 0) ? lr * 0.92f : lr * 0.52f;
                    float x = cx + (float) (Math.cos(a) * rad);
                    float y = cy + (float) (Math.sin(a) * rad);
                    if (i == 0) star.moveTo(x, y); else star.lineTo(x, y);
                }
                star.close();
                paint.setColor(Color.parseColor("#2EE6A8"));
                canvas.drawPath(star, paint);
            }
            // Anillo de la etiqueta y agujero central
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.argb(90, 255, 255, 255));
            paint.setStrokeWidth(2f);
            canvas.drawCircle(cx, cy, lr, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.parseColor("#0B0F14"));
            canvas.drawCircle(cx, cy, r * 0.045f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(Color.parseColor("#9FB0BC"));
            paint.setStrokeWidth(2f);
            canvas.drawCircle(cx, cy, r * 0.045f, paint);
            canvas.restore();
            if (spinning) {
                angle = (angle + 0.8f) % 360f;
                postInvalidateDelayed(16);
            }
        }
    }

    static String fmtTime(long ms) {
        long s = ms / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        if (h > 0) return String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec);
        return String.format(Locale.ROOT, "%d:%02d", m, sec);
    }
    static String stripExt(String name) {
        if (name == null) return "";
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(0, i) : name;
    }

    private final List<Track> musicTracks = new ArrayList<>();
    private final List<Track> videoTracks = new ArrayList<>();
    private final List<Track> visibleTracks = new ArrayList<>();
    private List<Track> queue = new ArrayList<>();
    private int queueIndex = -1;
    private boolean showingVideo = false;
    private boolean loading = false;
    private boolean askedPermsOnce = false;

    private MediaPlayer player;
    private boolean prepared = false;
    private boolean shuffle = false;
    private int repeatMode = 0; // 0 no, 1 todas, 2 una
    private final Random random = new Random();

    private ListView listView;
    private ArrayAdapter<Track> adapter;
    private EditText searchBox;
    private TextView statusText;
    private TextView nowTitle;
    private TextView timeCur;
    private TextView timeDur;
    private SeekBar seekBar;
    private Button playBtn;
    private Button shuffleBtn;
    private Button repeatBtn;
    private Button musicTabBtn;
    private Button videoTabBtn;
    private LinearLayout permPanel;
    private TextView permText;
    private SurfaceView surfaceView;
    private SurfaceHolder surfaceHolder;
    private boolean surfaceReady = false;
    private boolean seeking = false;
    private boolean seekingNow = false;

    // Pantalla "Ahora suena"
    private FrameLayout rootFrame;
    private LinearLayout listRoot;
    private LinearLayout nowRoot;
    private boolean nowVisible = false;
    private TextView nowHeader;
    private FrameLayout artContainer;
    private VinylView vinylView;
    private TextView bigTitle;
    private TextView bigArtist;
    private SeekBar nowSeek;
    private TextView nowTimeCur;
    private TextView nowTimeDur;
    private Button nowPlayBtn;
    private Button nowShuffleBtn;
    private Button nowRepeatBtn;
    private TextView queueLabel;
    private ListView queueList;
    private ArrayAdapter<Track> queueAdapter;
    private final List<Track> upNextTracks = new ArrayList<>();
    private final List<Integer> upNextIndices = new ArrayList<>();
    private String artworkKey = "";

    private final Map<String, Bitmap> thumbCache = new HashMap<>();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            updateProgress();
            handler.postDelayed(this, 500);
        }
    };

    private static final int BG = Color.parseColor("#0B0F14");
    private static final int CARD = Color.parseColor("#151C24");
    private static final int ACCENT = Color.parseColor("#2EE6A8");
    private static final int TEXT = Color.parseColor("#F2F5F7");
    private static final int SUB = Color.parseColor("#9FB0BC");

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            buildUi();
            setupPlayer();
            handleViewIntent(getIntent());
            startLibraryFlow();
        } catch (Exception e) {
            toast("OctaPlayer tuvo un problema al iniciar: " + safeMsg(e));
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        try { handleViewIntent(intent); } catch (Exception ignored) {}
    }

    @Override
    public void onBackPressed() {
        // Regresar a la lista sin detener la música.
        if (nowVisible) {
            hideNowPlaying();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        try { adjustNowLayout(); } catch (Exception ignored) {}
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Si volvió de Ajustes con el permiso concedido, recargar.
        try {
            if ((canReadAudio() || canReadVideo()) && musicTracks.isEmpty() && videoTracks.isEmpty() && !loading) {
                loadLibrary();
            }
        } catch (Exception ignored) {}
    }

    private String safeMsg(Exception e) {
        String m = e.getMessage();
        return m == null ? e.getClass().getSimpleName() : m;
    }

    // ---------- Permisos ----------
    private boolean granted(String perm) {
        try {
            return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
        } catch (Exception e) {
            return false;
        }
    }
    private boolean canReadAudio() {
        if (Build.VERSION.SDK_INT >= 33) return granted(Manifest.permission.READ_MEDIA_AUDIO);
        return granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }
    private boolean canReadVideo() {
        if (Build.VERSION.SDK_INT >= 34) {
            return granted(Manifest.permission.READ_MEDIA_VIDEO)
                    || granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
        }
        if (Build.VERSION.SDK_INT >= 33) return granted(Manifest.permission.READ_MEDIA_VIDEO);
        return granted(Manifest.permission.READ_EXTERNAL_STORAGE);
    }
    private boolean partialVideoOnly() {
        return Build.VERSION.SDK_INT >= 34
                && !granted(Manifest.permission.READ_MEDIA_VIDEO)
                && granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
    }

    private void startLibraryFlow() {
        if (canReadAudio() || canReadVideo()) {
            loadLibrary();
            return;
        }
        showPermPanel("OctaPlayer necesita permiso para leer la música y los videos de tu dispositivo y mostrártelos aquí. No usa internet ni sube nada.");
        if (!askedPermsOnce) {
            askedPermsOnce = true;
            try {
                new AlertDialog.Builder(this)
                        .setTitle("Permiso para tu música y videos")
                        .setMessage("Para mostrarte todos tus archivos de música y video sin que elijas carpetas, OctaPlayer necesita acceso a los archivos multimedia del dispositivo. Todo se queda en tu teléfono o tablet.")
                        .setPositiveButton("Permitir", (d, w) -> requestPerms())
                        .setNegativeButton("Ahora no", null)
                        .show();
            } catch (Exception e) {
                requestPerms();
            }
        }
    }

    private void requestPerms() {
        try {
            List<String> perms = new ArrayList<>();
            if (Build.VERSION.SDK_INT >= 33) {
                if (!canReadAudio()) perms.add(Manifest.permission.READ_MEDIA_AUDIO);
                if (!granted(Manifest.permission.READ_MEDIA_VIDEO)) perms.add(Manifest.permission.READ_MEDIA_VIDEO);
                if (Build.VERSION.SDK_INT >= 34 && !granted("android.permission.READ_MEDIA_VISUAL_USER_SELECTED")) {
                    perms.add("android.permission.READ_MEDIA_VISUAL_USER_SELECTED");
                }
            } else if (!canReadAudio()) {
                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            if (!perms.isEmpty()) {
                requestPermissions(perms.toArray(new String[0]), REQ_PERMS);
            } else {
                loadLibrary();
            }
        } catch (Exception e) {
            showPermPanel("No se pudo pedir el permiso (" + safeMsg(e) + "). Puedes concederlo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_PERMS) return;
        if (canReadAudio() || canReadVideo()) {
            loadLibrary();
        } else {
            showPermPanel("Sin permiso no puedo mostrar tu música ni tus videos. Toca «Pedir permiso» para intentarlo otra vez, o actívalo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
            statusText.setText("Permiso denegado.");
        }
    }

    private void showPermPanel(String msg) {
        if (permPanel != null) {
            permText.setText(msg);
            permPanel.setVisibility(View.VISIBLE);
        }
    }
    private void hidePermPanel() {
        if (permPanel != null) permPanel.setVisibility(View.GONE);
    }

    // ---------- UI ----------
    private Button makeButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(TEXT);
        b.setBackgroundColor(CARD);
        b.setAllCaps(false);
        return b;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        listRoot = root;
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        TextView header = new TextView(this);
        header.setText("✦ OctaPlayer");
        header.setTextColor(ACCENT);
        header.setTextSize(24);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);

        TextView sub = new TextView(this);
        sub.setText("Toda tu música y tus videos, sin internet ni anuncios.");
        sub.setTextColor(SUB);
        sub.setTextSize(13);
        root.addView(sub);

        // Pestañas
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(0, dp(10), 0, dp(6));
        musicTabBtn = makeButton("🎵 Mi música");
        videoTabBtn = makeButton("🎬 Video");
        Button refreshBtn = makeButton("↻");
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.setMargins(0, 0, dp(6), 0);
        tabs.addView(musicTabBtn, tlp);
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp2.setMargins(0, 0, dp(6), 0);
        tabs.addView(videoTabBtn, tlp2);
        tabs.addView(refreshBtn, new LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(tabs);

        musicTabBtn.setOnClickListener(v -> { showingVideo = false; refreshTabStyles(); applyFilter(); });
        videoTabBtn.setOnClickListener(v -> { showingVideo = true; refreshTabStyles(); applyFilter(); });
        refreshBtn.setOnClickListener(v -> {
            if (canReadAudio() || canReadVideo()) loadLibrary();
            else startLibraryFlow();
        });
        refreshTabStyles();

        // Panel de permiso
        permPanel = new LinearLayout(this);
        permPanel.setOrientation(LinearLayout.VERTICAL);
        permPanel.setBackgroundColor(CARD);
        permPanel.setPadding(dp(12), dp(10), dp(12), dp(10));
        permPanel.setVisibility(View.GONE);
        permText = new TextView(this);
        permText.setTextColor(TEXT);
        permText.setTextSize(14);
        permPanel.addView(permText);
        LinearLayout permRow = new LinearLayout(this);
        permRow.setOrientation(LinearLayout.HORIZONTAL);
        permRow.setPadding(0, dp(8), 0, 0);
        Button askBtn = makeButton("Pedir permiso");
        askBtn.setTextColor(ACCENT);
        Button settingsBtn = makeButton("Ir a Ajustes");
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.setMargins(0, 0, dp(6), 0);
        permRow.addView(askBtn, plp);
        permRow.addView(settingsBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        permPanel.addView(permRow);
        LinearLayout.LayoutParams ppLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ppLp.setMargins(0, dp(4), 0, dp(8));
        root.addView(permPanel, ppLp);
        askBtn.setOnClickListener(v -> requestPerms());
        settingsBtn.setOnClickListener(v -> {
            try {
                Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
                startActivity(i);
            } catch (Exception e) {
                toast("Abre Ajustes › Aplicaciones › OctaPlayer › Permisos.");
            }
        });

        searchBox = new EditText(this);
        searchBox.setHint("Buscar…");
        searchBox.setHintTextColor(SUB);
        searchBox.setTextColor(TEXT);
        searchBox.setBackgroundColor(CARD);
        searchBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        searchBox.setSingleLine(true);
        root.addView(searchBox);
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { applyFilter(); }
            public void afterTextChanged(Editable s) {}
        });

        statusText = new TextView(this);
        statusText.setText("Cargando tu biblioteca…");
        statusText.setTextColor(SUB);
        statusText.setTextSize(13);
        statusText.setPadding(0, dp(8), 0, dp(4));
        root.addView(statusText);

        listView = new ListView(this);
        listView.setBackgroundColor(BG);
        listView.setDividerHeight(1);
        adapter = new ArrayAdapter<Track>(this, 0, visibleTracks) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                LinearLayout row;
                ImageView cover;
                TextView t1;
                TextView t2;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof Object[]) {
                    row = (LinearLayout) convertView;
                    Object[] tags = (Object[]) row.getTag();
                    cover = (ImageView) tags[0];
                    t1 = (TextView) tags[1];
                    t2 = (TextView) tags[2];
                } else {
                    row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(10), dp(8), dp(10), dp(8));
                    cover = new ImageView(MainActivity.this);
                    cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    cover.setBackgroundColor(CARD);
                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(52), dp(52));
                    clp.setMargins(0, 0, dp(10), 0);
                    row.addView(cover, clp);
                    LinearLayout texts = new LinearLayout(MainActivity.this);
                    texts.setOrientation(LinearLayout.VERTICAL);
                    t1 = new TextView(MainActivity.this);
                    t1.setTextSize(16);
                    t1.setSingleLine(true);
                    t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    t2 = new TextView(MainActivity.this);
                    t2.setTextSize(13);
                    t2.setSingleLine(true);
                    t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    texts.addView(t1);
                    texts.addView(t2);
                    row.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    row.setTag(new Object[]{cover, t1, t2});
                }
                Track t = getItem(pos);
                if (t == null) return row;
                boolean isCurrent = t == currentTrack();
                t1.setText((t.isVideo ? "🎬 " : "🎵 ") + t.title);
                t1.setTextColor(isCurrent ? ACCENT : TEXT);
                t2.setText(t.displaySub());
                t2.setTextColor(SUB);
                row.setBackgroundColor(isCurrent ? CARD : BG);
                loadThumb(t, cover);
                return row;
            }
        };
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, pos, id) -> {
            try {
                if (pos < 0 || pos >= visibleTracks.size()) return;
                queue = new ArrayList<>(visibleTracks);
                queueIndex = pos;
                playCurrent();
                showNowPlaying();
            } catch (Exception e) {
                toast("No se pudo reproducir: " + safeMsg(e));
            }
        });
        root.addView(listView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Player bar
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setBackgroundColor(CARD);
        bar.setPadding(dp(12), dp(10), dp(12), dp(10));

        nowTitle = new TextView(this);
        nowTitle.setText("Sin reproducción");
        nowTitle.setTextColor(TEXT);
        nowTitle.setTextSize(16);
        nowTitle.setTypeface(Typeface.DEFAULT_BOLD);
        nowTitle.setSingleLine(true);
        bar.addView(nowTitle);

        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        timeCur = new TextView(this);
        timeCur.setText("0:00");
        timeCur.setTextColor(SUB);
        timeDur = new TextView(this);
        timeDur.setText("0:00");
        timeDur.setTextColor(SUB);
        seekBar = new SeekBar(this);
        timeRow.addView(timeCur);
        timeRow.addView(seekBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeRow.addView(timeDur);
        bar.addView(timeRow);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && prepared) timeCur.setText(fmtTime(p));
            }
            public void onStartTrackingTouch(SeekBar sb) { seeking = true; }
            public void onStopTrackingTouch(SeekBar sb) {
                seeking = false;
                if (prepared && player != null) {
                    try { player.seekTo(sb.getProgress()); } catch (Exception ignored) {}
                }
            }
        });

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        shuffleBtn = makeButton("🔀");
        Button prevBtn = makeButton("⏮");
        playBtn = makeButton("▶");
        playBtn.setTextSize(20);
        playBtn.setTextColor(ACCENT);
        Button nextBtn = makeButton("⏭");
        repeatBtn = makeButton("🔁");
        for (Button b : new Button[]{shuffleBtn, prevBtn, playBtn, nextBtn, repeatBtn}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            blp.setMargins(dp(3), 0, dp(3), 0);
            controls.addView(b, blp);
        }
        bar.addView(controls);

        shuffleBtn.setOnClickListener(v -> toggleShuffle());
        repeatBtn.setOnClickListener(v -> cycleRepeat());
        prevBtn.setOnClickListener(v -> playPrev());
        nextBtn.setOnClickListener(v -> playNext(false));
        playBtn.setOnClickListener(v -> togglePlay());

        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        barLp.setMargins(0, dp(8), 0, 0);
        root.addView(bar, barLp);
        bar.setOnClickListener(v -> {
            if (currentTrack() != null) showNowPlaying();
        });

        rootFrame = new FrameLayout(this);
        rootFrame.setBackgroundColor(BG);
        rootFrame.addView(root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildNowUi();
        rootFrame.addView(nowRoot, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(rootFrame);
    }

    // ---------- Pantalla "Ahora suena" ----------
    private void buildNowUi() {
        nowRoot = new LinearLayout(this);
        nowRoot.setOrientation(LinearLayout.VERTICAL);
        nowRoot.setBackgroundColor(BG);
        int pad = dp(14);
        nowRoot.setPadding(pad, pad, pad, pad);
        nowRoot.setVisibility(View.GONE);

        // Barra superior: regresar + título
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        Button backBtn = makeButton("⌄");
        backBtn.setTextSize(24);
        backBtn.setTextColor(ACCENT);
        backBtn.setContentDescription("Volver a la lista");
        backBtn.setOnClickListener(v -> hideNowPlaying());
        top.addView(backBtn, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
        nowHeader = new TextView(this);
        nowHeader.setText("Ahora suena");
        nowHeader.setTextColor(SUB);
        nowHeader.setTextSize(15);
        nowHeader.setTypeface(Typeface.DEFAULT_BOLD);
        nowHeader.setGravity(Gravity.CENTER);
        top.addView(nowHeader, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView spacer = new TextView(this);
        top.addView(spacer, new LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.WRAP_CONTENT));
        nowRoot.addView(top);

        // Vinilo / video
        artContainer = new FrameLayout(this);
        vinylView = new VinylView(this);
        FrameLayout.LayoutParams vLp = new FrameLayout.LayoutParams(dp(270), dp(270));
        vLp.gravity = Gravity.CENTER;
        artContainer.addView(vinylView, vLp);
        surfaceView = new SurfaceView(this);
        surfaceView.setVisibility(View.GONE);
        artContainer.addView(surfaceView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        surfaceHolder = surfaceView.getHolder();
        surfaceHolder.addCallback(new SurfaceHolder.Callback() {
            public void surfaceCreated(SurfaceHolder h) {
                surfaceReady = true;
                if (player != null && currentTrack() != null && currentTrack().isVideo) {
                    try { player.setSurface(h.getSurface()); } catch (Exception ignored) {}
                }
            }
            public void surfaceChanged(SurfaceHolder h, int f, int w, int ht) {}
            public void surfaceDestroyed(SurfaceHolder h) {
                surfaceReady = false;
                if (player != null) {
                    try { player.setSurface(null); } catch (Exception ignored) {}
                }
            }
        });
        LinearLayout.LayoutParams artLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(290));
        artLp.setMargins(0, dp(8), 0, dp(8));
        nowRoot.addView(artContainer, artLp);

        bigTitle = new TextView(this);
        bigTitle.setTextColor(TEXT);
        bigTitle.setTextSize(21);
        bigTitle.setTypeface(Typeface.DEFAULT_BOLD);
        bigTitle.setGravity(Gravity.CENTER);
        bigTitle.setSingleLine(true);
        bigTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowRoot.addView(bigTitle);

        bigArtist = new TextView(this);
        bigArtist.setTextColor(SUB);
        bigArtist.setTextSize(15);
        bigArtist.setGravity(Gravity.CENTER);
        bigArtist.setSingleLine(true);
        bigArtist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        nowRoot.addView(bigArtist);

        // Progreso
        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.setGravity(Gravity.CENTER_VERTICAL);
        timeRow.setPadding(0, dp(10), 0, 0);
        nowTimeCur = new TextView(this);
        nowTimeCur.setText("0:00");
        nowTimeCur.setTextColor(SUB);
        nowTimeDur = new TextView(this);
        nowTimeDur.setText("0:00");
        nowTimeDur.setTextColor(SUB);
        nowSeek = new SeekBar(this);
        timeRow.addView(nowTimeCur);
        timeRow.addView(nowSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        timeRow.addView(nowTimeDur);
        nowRoot.addView(timeRow);
        nowSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                if (fromUser && prepared) nowTimeCur.setText(fmtTime(p));
            }
            public void onStartTrackingTouch(SeekBar sb) { seekingNow = true; }
            public void onStopTrackingTouch(SeekBar sb) {
                seekingNow = false;
                if (prepared && player != null) {
                    try { player.seekTo(sb.getProgress()); } catch (Exception ignored) {}
                }
            }
        });

        // Controles grandes
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, dp(6), 0, dp(4));
        nowShuffleBtn = makeButton("🔀");
        nowShuffleBtn.setTextSize(18);
        Button nowPrevBtn = makeButton("⏮");
        nowPrevBtn.setTextSize(22);
        nowPlayBtn = makeButton("▶");
        nowPlayBtn.setTextSize(30);
        nowPlayBtn.setTextColor(ACCENT);
        Button nowNextBtn = makeButton("⏭");
        nowNextBtn.setTextSize(22);
        nowRepeatBtn = makeButton("🔁");
        nowRepeatBtn.setTextSize(18);
        for (Button b : new Button[]{nowShuffleBtn, nowPrevBtn, nowPlayBtn, nowNextBtn, nowRepeatBtn}) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, dp(58), 1f);
            blp.setMargins(dp(3), 0, dp(3), 0);
            controls.addView(b, blp);
        }
        nowRoot.addView(controls);
        nowShuffleBtn.setOnClickListener(v -> toggleShuffle());
        nowRepeatBtn.setOnClickListener(v -> cycleRepeat());
        nowPrevBtn.setOnClickListener(v -> playPrev());
        nowNextBtn.setOnClickListener(v -> playNext(false));
        nowPlayBtn.setOnClickListener(v -> togglePlay());

        // Cola: lo que sigue
        queueLabel = new TextView(this);
        queueLabel.setText("Siguen");
        queueLabel.setTextColor(ACCENT);
        queueLabel.setTextSize(15);
        queueLabel.setTypeface(Typeface.DEFAULT_BOLD);
        queueLabel.setPadding(0, dp(8), 0, dp(4));
        nowRoot.addView(queueLabel);

        queueList = new ListView(this);
        queueList.setBackgroundColor(BG);
        queueList.setDividerHeight(1);
        queueAdapter = new ArrayAdapter<Track>(this, 0, upNextTracks) {
            @Override
            public View getView(int pos, View convertView, ViewGroup parent) {
                LinearLayout row;
                TextView t1;
                TextView t2;
                if (convertView instanceof LinearLayout && convertView.getTag() instanceof Object[]) {
                    row = (LinearLayout) convertView;
                    Object[] tags = (Object[]) row.getTag();
                    t1 = (TextView) tags[0];
                    t2 = (TextView) tags[1];
                } else {
                    row = new LinearLayout(MainActivity.this);
                    row.setOrientation(LinearLayout.VERTICAL);
                    row.setPadding(dp(10), dp(7), dp(10), dp(7));
                    t1 = new TextView(MainActivity.this);
                    t1.setTextSize(15);
                    t1.setSingleLine(true);
                    t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    t2 = new TextView(MainActivity.this);
                    t2.setTextSize(12);
                    t2.setSingleLine(true);
                    t2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                    row.addView(t1);
                    row.addView(t2);
                    row.setTag(new Object[]{t1, t2});
                }
                Track t = getItem(pos);
                if (t == null) return row;
                t1.setText((pos + 1) + ".  " + (t.isVideo ? "🎬 " : "🎵 ") + t.title);
                t1.setTextColor(TEXT);
                t2.setText(t.displaySub());
                t2.setTextColor(SUB);
                row.setBackgroundColor(BG);
                return row;
            }
        };
        queueList.setAdapter(queueAdapter);
        queueList.setOnItemClickListener((parent, view, pos, id) -> {
            try {
                if (pos < 0 || pos >= upNextIndices.size()) return;
                int idx = upNextIndices.get(pos);
                if (idx < 0 || idx >= queue.size()) return;
                queueIndex = idx;
                playCurrent();
            } catch (Exception e) {
                toast("No se pudo reproducir: " + safeMsg(e));
            }
        });
        nowRoot.addView(queueList, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        adjustNowLayout();
    }

    private void adjustNowLayout() {
        if (artContainer == null || vinylView == null) return;
        boolean landscape = getResources().getConfiguration().orientation
                == Configuration.ORIENTATION_LANDSCAPE;
        int artH = landscape ? dp(150) : dp(290);
        int disc = landscape ? dp(140) : dp(270);
        ViewGroup.LayoutParams alp = artContainer.getLayoutParams();
        if (alp != null) {
            alp.height = artH;
            artContainer.setLayoutParams(alp);
        }
        FrameLayout.LayoutParams vLp = new FrameLayout.LayoutParams(disc, disc);
        vLp.gravity = Gravity.CENTER;
        vinylView.setLayoutParams(vLp);
    }

    private void showNowPlaying() {
        try {
            if (currentTrack() == null || nowRoot == null) return;
            nowVisible = true;
            nowRoot.setVisibility(View.VISIBLE);
            adjustNowLayout();
            updateNowPlaying();
        } catch (Exception e) {
            toast("No se pudo abrir la pantalla de reproducción.");
        }
    }

    private void hideNowPlaying() {
        try {
            nowVisible = false;
            if (nowRoot != null) nowRoot.setVisibility(View.GONE);
            if (vinylView != null) vinylView.setSpinning(false);
            if (adapter != null) adapter.notifyDataSetChanged();
        } catch (Exception ignored) {}
    }

    private void updateNowPlaying() {
        Track t = currentTrack();
        if (t == null || nowRoot == null) return;
        try {
            nowHeader.setText(t.isVideo ? "Video" : "Ahora suena");
            bigTitle.setText(t.title);
            StringBuilder sb = new StringBuilder();
            if (t.artist != null && !t.artist.isEmpty() && !"<unknown>".equals(t.artist)) sb.append(t.artist);
            if (t.album != null && !t.album.isEmpty() && !"<unknown>".equals(t.album)) {
                if (sb.length() > 0) sb.append("  •  ");
                sb.append(t.album);
            }
            if (sb.length() == 0) sb.append(t.isVideo ? "Video del dispositivo" : "Artista desconocido");
            bigArtist.setText(sb.toString());
            if (t.isVideo) {
                vinylView.setVisibility(View.GONE);
                vinylView.setSpinning(false);
                surfaceView.setVisibility(View.VISIBLE);
            } else {
                surfaceView.setVisibility(View.GONE);
                vinylView.setVisibility(View.VISIBLE);
                loadArtwork(t);
            }
            int dur = 0;
            try { if (prepared && player != null) dur = player.getDuration(); } catch (Exception ignored) {}
            if (dur <= 0 && t.durationMs > 0) dur = (int) Math.min(t.durationMs, Integer.MAX_VALUE);
            nowSeek.setMax(Math.max(dur, 0));
            nowTimeDur.setText(fmtTime(Math.max(dur, 0)));
            // Cola: siguientes en la lista actual (con vuelta si repetir todas).
            upNextTracks.clear();
            upNextIndices.clear();
            for (int i = queueIndex + 1; i < queue.size(); i++) {
                upNextTracks.add(queue.get(i));
                upNextIndices.add(i);
            }
            if (repeatMode == 1) {
                for (int i = 0; i < queueIndex && i < queue.size(); i++) {
                    upNextTracks.add(queue.get(i));
                    upNextIndices.add(i);
                }
            }
            queueLabel.setText(upNextTracks.isEmpty()
                    ? "No hay más pistas en la cola"
                    : (shuffle ? "Siguen en la lista (aleatorio activo)" : "Siguen"));
            if (queueAdapter != null) queueAdapter.notifyDataSetChanged();
            syncPlaybackUi();
        } catch (Exception ignored) {}
    }

    private void loadArtwork(final Track t) {
        final String key = "big:" + t.id + ":" + t.uri;
        artworkKey = key;
        Bitmap cached = thumbCache.get(key);
        if (cached != null) {
            vinylView.setArtwork(cached);
            return;
        }
        vinylView.setArtwork(null); // octagrama mientras carga o si no hay carátula
        if (Build.VERSION.SDK_INT < 29) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                bmp = getContentResolver().loadThumbnail(t.uri, new Size(dp(600), dp(600)), null);
            } catch (Exception ignored) {}
            if (bmp != null) {
                final Bitmap fb = bmp;
                runOnUiThread(() -> {
                    if (thumbCache.size() > 300) thumbCache.clear();
                    thumbCache.put(key, fb);
                    if (key.equals(artworkKey) && vinylView != null) vinylView.setArtwork(fb);
                });
            }
        }).start();
    }

    private void toggleShuffle() {
        shuffle = !shuffle;
        syncPlaybackUi();
        toast(shuffle ? "Aleatorio activado" : "Aleatorio desactivado");
        if (nowVisible) updateNowPlaying();
    }

    private void cycleRepeat() {
        repeatMode = (repeatMode + 1) % 3;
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
            if (playBtn != null && !"⏳".equals(playBtn.getText().toString())) playBtn.setText(icon);
            if (nowPlayBtn != null && !"⏳".equals(nowPlayBtn.getText().toString())) nowPlayBtn.setText(icon);
            if (shuffleBtn != null) shuffleBtn.setTextColor(shuffle ? ACCENT : TEXT);
            if (nowShuffleBtn != null) nowShuffleBtn.setTextColor(shuffle ? ACCENT : TEXT);
            String rep = repeatMode == 2 ? "🔂" : "🔁";
            int repColor = repeatMode == 0 ? TEXT : ACCENT;
            if (repeatBtn != null) { repeatBtn.setText(rep); repeatBtn.setTextColor(repColor); }
            if (nowRepeatBtn != null) { nowRepeatBtn.setText(rep); nowRepeatBtn.setTextColor(repColor); }
            if (vinylView != null && nowVisible && currentTrack() != null && !currentTrack().isVideo) {
                vinylView.setSpinning(playing);
            } else if (vinylView != null && !playing) {
                vinylView.setSpinning(false);
            }
        } catch (Exception ignored) {}
    }

    private void refreshTabStyles() {
        if (musicTabBtn == null || videoTabBtn == null) return;
        musicTabBtn.setText("🎵 Mi música" + (musicTracks.isEmpty() ? "" : " (" + musicTracks.size() + ")"));
        videoTabBtn.setText("🎬 Video" + (videoTracks.isEmpty() ? "" : " (" + videoTracks.size() + ")"));
        musicTabBtn.setTextColor(showingVideo ? TEXT : ACCENT);
        videoTabBtn.setTextColor(showingVideo ? ACCENT : TEXT);
        musicTabBtn.setTypeface(showingVideo ? Typeface.DEFAULT : Typeface.DEFAULT_BOLD);
        videoTabBtn.setTypeface(showingVideo ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Exception ignored) {}
    }

    private void loadThumb(final Track t, final ImageView cover) {
        final String key = (t.isVideo ? "v" : "a") + t.id + ":" + t.uri;
        cover.setTag(key);
        Bitmap cached = thumbCache.get(key);
        if (cached != null) {
            cover.setImageBitmap(cached);
            return;
        }
        cover.setImageBitmap(null);
        if (Build.VERSION.SDK_INT < 29) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try {
                bmp = getContentResolver().loadThumbnail(t.uri, new Size(dp(104), dp(104)), null);
            } catch (Exception ignored) {}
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

    // ---------- Biblioteca (MediaStore) ----------
    private void loadLibrary() {
        if (loading) return;
        loading = true;
        hidePermPanel();
        statusText.setText("Cargando tu biblioteca…");
        final boolean wantAudio = canReadAudio();
        final boolean wantVideo = canReadVideo();
        new Thread(() -> {
            List<Track> music = new ArrayList<>();
            List<Track> video = new ArrayList<>();
            String error = null;
            try {
                if (wantAudio) music = queryMedia(false);
            } catch (Exception e) {
                error = "música: " + safeMsg(e);
            }
            try {
                if (wantVideo) video = queryMedia(true);
            } catch (Exception e) {
                error = (error == null ? "" : error + " · ") + "video: " + safeMsg(e);
            }
            final List<Track> fMusic = music;
            final List<Track> fVideo = video;
            final String fError = error;
            runOnUiThread(() -> {
                loading = false;
                musicTracks.clear();
                musicTracks.addAll(fMusic);
                videoTracks.clear();
                videoTracks.addAll(fVideo);
                refreshTabStyles();
                if (fError != null) {
                    statusText.setText("Hubo un problema leyendo parte de tu biblioteca (" + fError + ").");
                }
                if (!wantAudio && !wantVideo) {
                    showPermPanel("OctaPlayer necesita permiso para leer la música y los videos de tu dispositivo.");
                } else if (!wantAudio) {
                    showPermPanel("Falta el permiso de música: solo puedo mostrarte los videos. Toca «Pedir permiso» para concederlo.");
                } else if (!wantVideo) {
                    showPermPanel("Falta el permiso de video: solo puedo mostrarte la música. Toca «Pedir permiso» para concederlo.");
                } else if (partialVideoOnly()) {
                    showPermPanel("Diste acceso limitado a videos: solo aparecen los que elegiste. Si quieres verlos todos, concede acceso completo en Ajustes › Aplicaciones › OctaPlayer › Permisos.");
                }
                applyFilter();
            });
        }).start();
    }

    private List<Track> queryMedia(boolean video) {
        List<Track> out = new ArrayList<>();
        Uri collection = video
                ? MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                : MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        String[] projection = video
                ? new String[]{
                        MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.TITLE,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DURATION,
                        MediaStore.Video.Media.ARTIST,
                        MediaStore.Video.Media.ALBUM}
                : new String[]{
                        MediaStore.Audio.Media._ID,
                        MediaStore.Audio.Media.TITLE,
                        MediaStore.Audio.Media.DISPLAY_NAME,
                        MediaStore.Audio.Media.DURATION,
                        MediaStore.Audio.Media.ARTIST,
                        MediaStore.Audio.Media.ALBUM};
        String sort = MediaStore.MediaColumns.TITLE + " COLLATE NOCASE ASC";
        Cursor c = null;
        try {
            c = getContentResolver().query(collection, projection, null, null, sort);
            if (c == null) return out;
            int iId = c.getColumnIndex(projection[0]);
            int iTitle = c.getColumnIndex(projection[1]);
            int iName = c.getColumnIndex(projection[2]);
            int iDur = c.getColumnIndex(projection[3]);
            int iArtist = c.getColumnIndex(projection[4]);
            int iAlbum = c.getColumnIndex(projection[5]);
            while (c.moveToNext()) {
                try {
                    if (iId < 0 || c.isNull(iId)) continue;
                    long id = c.getLong(iId);
                    Track t = new Track(id, ContentUris.withAppendedId(collection, id), video);
                    t.fileName = iName >= 0 && !c.isNull(iName) ? c.getString(iName) : "";
                    String title = iTitle >= 0 && !c.isNull(iTitle) ? c.getString(iTitle) : null;
                    t.title = (title != null && !title.trim().isEmpty())
                            ? title.trim() : stripExt(t.fileName);
                    if (t.title.isEmpty()) t.title = "Sin título";
                    t.artist = iArtist >= 0 && !c.isNull(iArtist) ? c.getString(iArtist) : "";
                    t.album = iAlbum >= 0 && !c.isNull(iAlbum) ? c.getString(iAlbum) : "";
                    t.durationMs = iDur >= 0 && !c.isNull(iDur) ? c.getLong(iDur) : -1;
                    out.add(t);
                } catch (Exception ignored) {}
            }
        } finally {
            if (c != null) {
                try { c.close(); } catch (Exception ignored) {}
            }
        }
        return out;
    }

    private void applyFilter() {
        try {
            List<Track> source = showingVideo ? videoTracks : musicTracks;
            String q = searchBox == null ? "" : searchBox.getText().toString().trim().toLowerCase(Locale.ROOT);
            visibleTracks.clear();
            for (Track t : source) {
                if (q.isEmpty()
                        || t.title.toLowerCase(Locale.ROOT).contains(q)
                        || (t.artist != null && t.artist.toLowerCase(Locale.ROOT).contains(q))
                        || (t.album != null && t.album.toLowerCase(Locale.ROOT).contains(q))
                        || (t.fileName != null && t.fileName.toLowerCase(Locale.ROOT).contains(q))) {
                    visibleTracks.add(t);
                }
            }
            if (adapter != null) adapter.notifyDataSetChanged();
            refreshTabStyles();
            if (!loading) {
                if (showingVideo && !canReadVideo()) {
                    statusText.setText("Sin permiso de video todavía.");
                } else if (!showingVideo && !canReadAudio()) {
                    statusText.setText("Sin permiso de música todavía.");
                } else if (source.isEmpty()) {
                    statusText.setText(showingVideo
                            ? "No encontré videos en el dispositivo."
                            : "No encontré música en el dispositivo.");
                } else if (!q.isEmpty()) {
                    statusText.setText(visibleTracks.size() + " resultado(s) de " + source.size() + ".");
                } else {
                    statusText.setText(source.size() + (showingVideo ? " video(s)." : " canción(es).")
                            + " Toca una para reproducir.");
                }
            }
        } catch (Exception e) {
            statusText.setText("Problema mostrando la lista: " + safeMsg(e));
        }
    }

    private void handleViewIntent(Intent intent) {
        if (intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            Uri u = intent.getData();
            String type = null;
            try { type = getContentResolver().getType(u); } catch (Exception ignored) {}
            if (type == null) type = intent.getType();
            boolean isVideo = type != null && type.startsWith("video/");
            Track t = new Track(-1, u, isVideo);
            t.title = "Archivo abierto";
            t.fileName = u.getLastPathSegment() == null ? "" : u.getLastPathSegment();
            queue = new ArrayList<>();
            queue.add(t);
            queueIndex = 0;
            // Reproducir cuando la UI ya existe.
            handler.post(() -> { playCurrent(); showNowPlaying(); });
        }
    }

    // ---------- Player ----------
    private void setupPlayer() {
        player = new MediaPlayer();
        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        } catch (Exception ignored) {}
        player.setOnPreparedListener(mp -> {
            try {
                prepared = true;
                int dur = mp.getDuration();
                seekBar.setMax(Math.max(dur, 0));
                timeDur.setText(fmtTime(Math.max(dur, 0)));
                mp.start();
                playBtn.setText("⏸");
                if (nowPlayBtn != null) nowPlayBtn.setText("⏸");
                Track ct = currentTrack();
                if (ct != null && ct.isVideo && surfaceReady) {
                    try { mp.setSurface(surfaceHolder.getSurface()); } catch (Exception ignored) {}
                }
                if (nowVisible) updateNowPlaying();
                syncPlaybackUi();
                handler.removeCallbacks(ticker);
                handler.post(ticker);
            } catch (Exception e) {
                toast("No se pudo iniciar la reproducción.");
            }
        });
        player.setOnCompletionListener(mp -> {
            try {
                if (repeatMode == 2) {
                    mp.seekTo(0);
                    mp.start();
                } else {
                    playNext(true);
                }
            } catch (Exception ignored) {}
        });
        player.setOnErrorListener((mp, what, extra) -> {
            toast("No se pudo reproducir este archivo (formato no soportado o archivo ya no existe).");
            prepared = false;
            playBtn.setText("▶");
            if (nowPlayBtn != null) nowPlayBtn.setText("▶");
            if (vinylView != null) vinylView.setSpinning(false);
            return true;
        });
    }

    private Track currentTrack() {
        if (queueIndex >= 0 && queueIndex < queue.size()) return queue.get(queueIndex);
        return null;
    }

    private void playCurrent() {
        Track t = currentTrack();
        if (t == null || player == null) return;
        try {
            prepared = false;
            player.reset();
            player.setDataSource(this, t.uri);
            if (t.isVideo) {
                if (vinylView != null) { vinylView.setVisibility(View.GONE); vinylView.setSpinning(false); }
                surfaceView.setVisibility(View.VISIBLE);
                if (surfaceReady && nowVisible) player.setSurface(surfaceHolder.getSurface());
                else player.setSurface(null);
            } else {
                surfaceView.setVisibility(View.GONE);
                player.setSurface(null);
                if (vinylView != null) vinylView.setVisibility(View.VISIBLE);
            }
            nowTitle.setText((t.isVideo ? "🎬 " : "🎵 ") + t.title
                    + (t.artist == null || t.artist.isEmpty() || "<unknown>".equals(t.artist)
                            ? "" : " — " + t.artist));
            seekBar.setProgress(0);
            timeCur.setText("0:00");
            timeDur.setText(t.durationMs > 0 ? fmtTime(t.durationMs) : "0:00");
            playBtn.setText("⏳");
            if (nowPlayBtn != null) nowPlayBtn.setText("⏳");
            if (nowSeek != null) nowSeek.setProgress(0);
            if (nowTimeCur != null) nowTimeCur.setText("0:00");
            player.prepareAsync();
            if (adapter != null) adapter.notifyDataSetChanged();
            if (nowVisible) updateNowPlaying();
        } catch (Exception e) {
            prepared = false;
            playBtn.setText("▶");
            if (nowPlayBtn != null) nowPlayBtn.setText("▶");
            if (vinylView != null) vinylView.setSpinning(false);
            toast("Error al abrir el archivo: " + safeMsg(e));
        }
    }

    private void togglePlay() {
        try {
            if (currentTrack() == null) {
                if (!visibleTracks.isEmpty()) {
                    queue = new ArrayList<>(visibleTracks);
                    queueIndex = 0;
                    playCurrent();
                    showNowPlaying();
                } else {
                    toast("No hay nada para reproducir en este apartado.");
                }
                return;
            }
            if (!prepared || player == null) return;
            if (player.isPlaying()) {
                player.pause();
            } else {
                player.start();
            }
            playBtn.setText(player.isPlaying() ? "⏸" : "▶");
            if (nowPlayBtn != null) nowPlayBtn.setText(player.isPlaying() ? "⏸" : "▶");
            syncPlaybackUi();
        } catch (Exception e) {
            toast("No se pudo reproducir: " + safeMsg(e));
        }
    }

    private void playNext(boolean auto) {
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int n;
            do { n = random.nextInt(queue.size()); } while (n == queueIndex);
            queueIndex = n;
        } else if (queueIndex + 1 < queue.size()) {
            queueIndex++;
        } else if (repeatMode == 1 || !auto) {
            queueIndex = 0;
        } else {
            playBtn.setText("▶");
            if (nowPlayBtn != null) nowPlayBtn.setText("▶");
            if (vinylView != null) vinylView.setSpinning(false);
            return;
        }
        playCurrent();
    }

    private void playPrev() {
        if (queue.isEmpty()) return;
        try {
            if (prepared && player != null && player.getCurrentPosition() > 3000) {
                player.seekTo(0);
                return;
            }
        } catch (Exception ignored) {}
        queueIndex = queueIndex - 1 < 0 ? queue.size() - 1 : queueIndex - 1;
        playCurrent();
    }

    private void updateProgress() {
        if (prepared && player != null) {
            try {
                int pos = player.getCurrentPosition();
                if (!seeking) {
                    seekBar.setProgress(pos);
                    timeCur.setText(fmtTime(pos));
                }
                if (nowVisible && !seekingNow && nowSeek != null) {
                    nowSeek.setProgress(pos);
                    nowTimeCur.setText(fmtTime(pos));
                }
            } catch (Exception ignored) {}
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (player != null) {
            try { player.release(); } catch (Exception ignored) {}
            player = null;
        }
        super.onDestroy();
    }
}
