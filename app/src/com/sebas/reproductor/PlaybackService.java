package com.sebas.reproductor;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Size;
import android.view.KeyEvent;
import android.view.Surface;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Servicio en primer plano dueño del MediaPlayer, la cola y el estado.
 * La música sigue al salir de la app, cambiar de app o apagar la pantalla.
 * La Activity se enlaza y solo refleja el estado; no hay reproductores duplicados.
 */
public class PlaybackService extends Service {

    public static final String ACTION_TOGGLE = "com.sebas.reproductor.TOGGLE";
    public static final String ACTION_NEXT = "com.sebas.reproductor.NEXT";
    public static final String ACTION_PREV = "com.sebas.reproductor.PREV";
    public static final String ACTION_CLOSE = "com.sebas.reproductor.CLOSE";
    public static final String EXTRA_OPEN_NOW = "open_now";
    private static final String CHANNEL_ID = "octaplayer_reproduccion";
    private static final int NOTIF_ID = 1401;

    public interface Listener {
        void onStateChanged();
        void onError(String mensaje);
    }

    public class LocalBinder extends Binder {
        PlaybackService getService() { return PlaybackService.this; }
    }
    private final IBinder binder = new LocalBinder();
    private Listener listener;

    // Estado de reproducción (dueño: este servicio)
    MediaPlayer player;
    List<MainActivity.Track> queue = new ArrayList<>();
    int queueIndex = -1;
    boolean prepared = false, shuffle = false;
    int repeatMode = 0;
    float speed = 1f;
    int abA = -1, abB = -1;
    private Bitmap artwork;
    private String artworkKey = "";
    private final Random random = new Random();
    private boolean foreground = false;
    private boolean resumeOnFocusGain = false;
    private boolean ducked = false;

    private MediaSession session;
    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable abTicker = new Runnable() {
        @Override public void run() {
            try {
                if (prepared && player != null && abA >= 0 && abB > abA
                        && player.isPlaying() && player.getCurrentPosition() >= abB)
                    player.seekTo(abA);
            } catch (Exception ignored) {}
            handler.postDelayed(this, 400);
        }
    };
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // Al desconectar audífonos, pausa para no sonar por la bocina.
            if (AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(i.getAction())) pausePlayback();
        }
    };
    private boolean noisyRegistered = false;

    @Override public void onCreate() {
        super.onCreate();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        createChannel();
        setupPlayer();
        setupSession();
        try {
            registerReceiver(noisyReceiver, new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
            noisyRegistered = true;
        } catch (Exception ignored) {}
        handler.post(abTicker);
    }

    @Override public IBinder onBind(Intent intent) { return binder; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION_TOGGLE.equals(action)) toggle();
        else if (ACTION_NEXT.equals(action)) playNext(false);
        else if (ACTION_PREV.equals(action)) playPrev();
        else if (ACTION_CLOSE.equals(action)) { closePlayback(); return START_NOT_STICKY; }
        // Si el sistema mata el proceso, no resucitar sin pista cargada.
        return currentTrack() != null ? START_STICKY : START_NOT_STICKY;
    }

    @Override public void onTaskRemoved(Intent rootIntent) {
        // Quitar la app de recientes NO detiene la música: es lo pedido.
        // Solo se cierra desde la acción ✕ de la notificación.
        super.onTaskRemoved(rootIntent);
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(abTicker);
        if (noisyRegistered) { try { unregisterReceiver(noisyReceiver); } catch (Exception ignored) {} }
        abandonFocus();
        if (session != null) { try { session.setActive(false); session.release(); } catch (Exception ignored) {} }
        if (player != null) { try { player.release(); } catch (Exception ignored) {} player = null; }
        super.onDestroy();
    }

    void setListener(Listener l) { listener = l; }
    private void notifyListener() { if (listener != null) try { listener.onStateChanged(); } catch (Exception ignored) {} }
    private void notifyError(String m) { if (listener != null) try { listener.onError(m); } catch (Exception ignored) {} }

    MainActivity.Track currentTrack() {
        return (queueIndex >= 0 && queueIndex < queue.size()) ? queue.get(queueIndex) : null;
    }
    boolean isPlayingSafe() {
        try { return prepared && player != null && player.isPlaying(); }
        catch (Exception e) { return false; }
    }
    int positionSafe() {
        try { return prepared && player != null ? player.getCurrentPosition() : 0; }
        catch (Exception e) { return 0; }
    }
    int durationSafe() {
        try { return prepared && player != null ? player.getDuration() : 0; }
        catch (Exception e) { return 0; }
    }

    // ---------- Reproductor ----------
    private void setupPlayer() {
        player = new MediaPlayer();
        try {
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setWakeMode(getApplicationContext(), PowerManager.PARTIAL_WAKE_LOCK);
        } catch (Exception ignored) {}
        player.setOnPreparedListener(mp -> {
            try {
                prepared = true;
                if (speed != 1f) applySpeedInternal(speed);
                requestFocus();
                mp.start();
                updateNotificationAndSession();
                notifyListener();
            } catch (Exception e) { notifyError("No se pudo iniciar la reproducción."); }
        });
        player.setOnCompletionListener(mp -> {
            try {
                if (repeatMode == 2) { mp.seekTo(0); mp.start(); updateNotificationAndSession(); notifyListener(); }
                else playNext(true);
            } catch (Exception ignored) {}
        });
        player.setOnErrorListener((mp, what, extra) -> {
            prepared = false;
            try { mp.reset(); } catch (Exception ignored) {}
            String motivo = extra == MediaPlayer.MEDIA_ERROR_IO ? "no se pudo leer el archivo (¿se movió o se borró?)"
                    : extra == MediaPlayer.MEDIA_ERROR_MALFORMED ? "el archivo está dañado o incompleto"
                    : extra == MediaPlayer.MEDIA_ERROR_UNSUPPORTED ? "formato o códec no soportado por el equipo"
                    : extra == MediaPlayer.MEDIA_ERROR_TIMED_OUT ? "tardó demasiado en abrirse"
                    : "formato no soportado o archivo ya no existe";
            notifyError("No se pudo reproducir: " + motivo + ". Toca otra pista para reintentar.");
            updateNotificationAndSession();
            notifyListener();
            return true;
        });
    }

    /** La Activity entrega cola/índice/modos; el servicio reproduce y se queda con el estado. */
    void playQueue(List<MainActivity.Track> q, int index, boolean shuffleMode, int repeat, float spd) {
        queue = q == null ? new ArrayList<>() : new ArrayList<>(q);
        queueIndex = index;
        shuffle = shuffleMode;
        repeatMode = repeat;
        speed = spd;
        playCurrent();
    }

    void playCurrent() {
        MainActivity.Track t = currentTrack();
        if (t == null || player == null) return;
        try {
            prepared = false;
            abA = -1; abB = -1;
            player.reset();
            player.setDataSource(this, t.uri);
            player.setSurface(null); // la Activity reengancha la imagen si está visible
            requestFocus();
            startForegroundWithNotification();
            player.prepareAsync();
            loadArtworkAsync(t);
            updateNotificationAndSession();
            notifyListener();
        } catch (Exception e) {
            prepared = false;
            notifyError("Error al abrir el archivo: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            updateNotificationAndSession();
            notifyListener();
        }
    }

    void toggle() {
        try {
            if (currentTrack() == null || player == null) return;
            if (!prepared) { playCurrent(); return; } // reintento limpio
            if (player.isPlaying()) pausePlayback();
            else { requestFocus(); player.start(); startForegroundWithNotification(); }
            updateNotificationAndSession();
            notifyListener();
        } catch (Exception e) { notifyError("No se pudo reproducir."); }
    }

    void pausePlayback() {
        try { if (prepared && player != null && player.isPlaying()) player.pause(); } catch (Exception ignored) {}
        updateNotificationAndSession();
        notifyListener();
    }

    void playNext(boolean auto) {
        if (queue.isEmpty()) return;
        if (shuffle && queue.size() > 1) {
            int n;
            do { n = random.nextInt(queue.size()); } while (n == queueIndex);
            queueIndex = n;
        } else if (queueIndex + 1 < queue.size()) queueIndex++;
        else if (repeatMode == 1 || !auto) queueIndex = 0;
        else { // fin de la cola: queda en pausa con la última pista
            updateNotificationAndSession();
            notifyListener();
            return;
        }
        playCurrent();
    }

    void playPrev() {
        if (queue.isEmpty()) return;
        try {
            if (prepared && player != null && player.getCurrentPosition() > 3000) {
                player.seekTo(0);
                updateNotificationAndSession();
                notifyListener();
                return;
            }
        } catch (Exception ignored) {}
        queueIndex = queueIndex - 1 < 0 ? queue.size() - 1 : queueIndex - 1;
        playCurrent();
    }

    void seekTo(int ms) {
        try { if (prepared && player != null) player.seekTo(ms); } catch (Exception ignored) {}
        updateNotificationAndSession();
    }

    /**
     * Quita pistas eliminadas del dispositivo de la cola (v1.5).
     * Si la que suena se borró, avanza a la siguiente; si no queda ninguna
     * después, se detiene limpio; si la cola queda vacía, cierra el servicio.
     */
    void removeTracks(java.util.Set<String> keys) {
        if (keys == null || keys.isEmpty() || queue.isEmpty()) return;
        MainActivity.Track cur = currentTrack();
        boolean curRemoved = cur != null && keys.contains(cur.key());
        boolean wasPlaying = isPlayingSafe();
        if (!curRemoved) {
            queue.removeIf(t -> keys.contains(t.key()));
            if (cur != null) queueIndex = queue.indexOf(cur);
            updateNotificationAndSession();
            notifyListener();
            return;
        }
        // Índice de la siguiente pista que sobrevive tras la actual.
        int nextIndex = -1;
        for (int i = queueIndex + 1; i < queue.size(); i++) {
            if (!keys.contains(queue.get(i).key())) { nextIndex = i; break; }
        }
        MainActivity.Track next = nextIndex >= 0 ? queue.get(nextIndex) : null;
        queue.removeIf(t -> keys.contains(t.key()));
        if (queue.isEmpty()) { closePlayback(); return; }
        if (next != null) {
            queueIndex = queue.indexOf(next);
            if (wasPlaying) {
                playCurrent();
            } else {
                // Estaba en pausa: queda cargada la siguiente sin sonar sola.
                try { if (player != null) player.reset(); } catch (Exception ignored) {}
                prepared = false;
                abA = -1; abB = -1;
                artwork = null; artworkKey = "";
                updateNotificationAndSession();
                notifyListener();
            }
        } else {
            // No hay siguiente: detener limpio, cola queda en la última pista.
            try { if (player != null) { player.stop(); player.reset(); } } catch (Exception ignored) {}
            prepared = false;
            abA = -1; abB = -1;
            queueIndex = queue.size() - 1;
            artwork = null; artworkKey = "";
            updateNotificationAndSession();
            notifyListener();
        }
    }

    void setShuffle(boolean s) { shuffle = s; notifyListener(); }
    void setRepeatMode(int r) { repeatMode = r; notifyListener(); }
    void setAB(int a, int b) { abA = a; abB = b; notifyListener(); }

    /** @return false si el archivo no admite cambiar la velocidad. */
    boolean setSpeed(float s) {
        speed = s;
        if (prepared && player != null) {
            if (!applySpeedInternal(s)) { speed = 1f; notifyListener(); return false; }
        }
        notifyListener();
        return true;
    }
    private boolean applySpeedInternal(float s) {
        try {
            PlaybackParams pp = new PlaybackParams();
            pp.setSpeed(s);
            try { pp.setPitch(1f); } catch (Exception ignored) {}
            player.setPlaybackParams(pp);
            return true;
        } catch (Exception e) { return false; }
    }

    void attachSurface(Surface surface) {
        try {
            if (player != null) {
                player.setSurface(surface);
                // Viendo video, la pantalla no se apaga sola.
                try { player.setScreenOnWhilePlaying(true); } catch (Exception ignored) {}
            }
        } catch (Exception ignored) {}
    }
    void detachSurface() {
        try {
            if (player != null) {
                try { player.setScreenOnWhilePlaying(false); } catch (Exception ignored) {}
                player.setSurface(null);
            }
        } catch (Exception ignored) {}
    }

    /** Cierre de verdad desde la notificación: detiene todo y quita la notificación. */
    void closePlayback() {
        try { if (player != null) { player.stop(); player.reset(); } } catch (Exception ignored) {}
        prepared = false;
        queue = new ArrayList<>();
        queueIndex = -1;
        abA = -1; abB = -1;
        artwork = null; artworkKey = "";
        abandonFocus();
        if (session != null) {
            try {
                session.setPlaybackState(new PlaybackState.Builder()
                        .setState(PlaybackState.STATE_STOPPED, 0, 0f).build());
                session.setActive(false);
            } catch (Exception ignored) {}
        }
        try { stopForeground(STOP_FOREGROUND_REMOVE); } catch (Exception ignored) {}
        foreground = false;
        notifyListener();
        stopSelf();
    }

    // ---------- Audio focus ----------
    private void requestFocus() {
        try {
            if (audioManager == null) return;
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                        .setOnAudioFocusChangeListener(change -> {
                            try {
                                if (change == AudioManager.AUDIOFOCUS_LOSS) {
                                    resumeOnFocusGain = false;
                                    pausePlayback();
                                } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                                    resumeOnFocusGain = isPlayingSafe();
                                    pausePlayback();
                                } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                                    ducked = true;
                                    if (player != null) player.setVolume(0.25f, 0.25f);
                                } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
                                    if (ducked) {
                                        ducked = false;
                                        if (player != null) player.setVolume(1f, 1f);
                                    }
                                    if (resumeOnFocusGain) {
                                        resumeOnFocusGain = false;
                                        if (prepared && player != null && !player.isPlaying()) {
                                            player.start();
                                            startForegroundWithNotification();
                                            updateNotificationAndSession();
                                            notifyListener();
                                        }
                                    }
                                }
                            } catch (Exception ignored) {}
                        })
                        .build();
            }
            audioManager.requestAudioFocus(focusRequest);
        } catch (Exception ignored) {}
    }
    private void abandonFocus() {
        try {
            if (audioManager != null && focusRequest != null)
                audioManager.abandonAudioFocusRequest(focusRequest);
        } catch (Exception ignored) {}
    }

    // ---------- MediaSession (bloqueo, audífonos, Bluetooth) ----------
    private void setupSession() {
        try {
            session = new MediaSession(this, "OctaPlayer");
            session.setCallback(new MediaSession.Callback() {
                @Override public void onPlay() { if (!isPlayingSafe()) toggle(); }
                @Override public void onPause() { pausePlayback(); }
                @Override public void onSkipToNext() { playNext(false); }
                @Override public void onSkipToPrevious() { playPrev(); }
                @Override public void onStop() { closePlayback(); }
                @Override public void onSeekTo(long pos) { seekTo((int) pos); }
                @Override public boolean onMediaButtonEvent(Intent intent) {
                    try {
                        KeyEvent ke = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                        if (ke != null && ke.getAction() == KeyEvent.ACTION_DOWN) {
                            switch (ke.getKeyCode()) {
                                case KeyEvent.KEYCODE_MEDIA_PLAY: onPlay(); return true;
                                case KeyEvent.KEYCODE_MEDIA_PAUSE: onPause(); return true;
                                case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                                case KeyEvent.KEYCODE_HEADSETHOOK: toggle(); return true;
                                case KeyEvent.KEYCODE_MEDIA_NEXT: playNext(false); return true;
                                case KeyEvent.KEYCODE_MEDIA_PREVIOUS: playPrev(); return true;
                                case KeyEvent.KEYCODE_MEDIA_STOP: closePlayback(); return true;
                            }
                        }
                    } catch (Exception ignored) {}
                    return super.onMediaButtonEvent(intent);
                }
            });
            session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS
                    | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        } catch (Exception ignored) {}
    }

    private void updateSession() {
        if (session == null) return;
        try {
            MainActivity.Track t = currentTrack();
            if (t == null) { session.setActive(false); return; }
            session.setActive(true);
            MediaMetadata.Builder mb = new MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, t.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, t.artistOrUnknown())
                    .putString(MediaMetadata.METADATA_KEY_ALBUM,
                            t.album == null || t.album.isEmpty() ? "" : t.album)
                    .putLong(MediaMetadata.METADATA_KEY_DURATION,
                            durationSafe() > 0 ? durationSafe() : Math.max(t.durationMs, 0));
            if (artwork != null) {
                mb.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork);
                mb.putBitmap(MediaMetadata.METADATA_KEY_ART, artwork);
            }
            session.setMetadata(mb.build());
            boolean playing = isPlayingSafe();
            long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE
                    | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT
                    | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO
                    | PlaybackState.ACTION_STOP;
            session.setPlaybackState(new PlaybackState.Builder()
                    .setActions(actions)
                    .setState(playing ? PlaybackState.STATE_PLAYING
                                    : prepared ? PlaybackState.STATE_PAUSED
                                    : PlaybackState.STATE_BUFFERING,
                            positionSafe(), playing ? speed : 0f)
                    .build());
        } catch (Exception ignored) {}
    }

    // ---------- Notificación ----------
    private void createChannel() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID,
                        "Reproducción de OctaPlayer", NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Controles de reproducción en segundo plano");
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
        } catch (Exception ignored) {}
    }

    private PendingIntent serviceAction(String action, int code) {
        Intent i = new Intent(this, PlaybackService.class).setAction(action);
        return PendingIntent.getService(this, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private Notification buildNotification() {
        MainActivity.Track t = currentTrack();
        boolean playing = isPlayingSafe();
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        open.putExtra(EXTRA_OPEN_NOW, true);
        PendingIntent contentPi = PendingIntent.getActivity(this, 10, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setContentTitle(t == null ? "OctaPlayer" : t.title)
                .setContentText(t == null ? "" : t.artistOrUnknown()
                        + (t.album != null && !t.album.isEmpty() && !"<unknown>".equals(t.album)
                           ? "  •  " + t.album : ""))
                .setContentIntent(contentPi)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setOngoing(playing)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_previous, "Anterior",
                        serviceAction(ACTION_PREV, 11)).build())
                .addAction(new Notification.Action.Builder(
                        playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                        playing ? "Pausar" : "Reproducir",
                        serviceAction(ACTION_TOGGLE, 12)).build())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_next, "Siguiente",
                        serviceAction(ACTION_NEXT, 13)).build())
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "Cerrar",
                        serviceAction(ACTION_CLOSE, 14)).build());
        if (artwork != null) b.setLargeIcon(artwork);
        try {
            Notification.MediaStyle style = new Notification.MediaStyle()
                    .setShowActionsInCompactView(0, 1, 2);
            if (session != null) style.setMediaSession(session.getSessionToken());
            b.setStyle(style);
        } catch (Exception ignored) {}
        return b.build();
    }

    private void startForegroundWithNotification() {
        if (currentTrack() == null) return;
        try {
            Notification n = buildNotification();
            if (Build.VERSION.SDK_INT >= 29)
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            else
                startForeground(NOTIF_ID, n);
            foreground = true;
        } catch (Exception ignored) {}
    }

    private void updateNotificationAndSession() {
        updateSession();
        if (currentTrack() == null) return;
        // Sigue en primer plano también en pausa con pista cargada, para que
        // Android no mate el proceso y la notificación conserve los controles.
        if (!foreground) startForegroundWithNotification();
        else {
            try {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.notify(NOTIF_ID, buildNotification());
            } catch (Exception ignored) {}
        }
    }

    private void loadArtworkAsync(final MainActivity.Track t) {
        final String key = t.key();
        if (key.equals(artworkKey) && artwork != null) return;
        artworkKey = key;
        artwork = null;
        if (Build.VERSION.SDK_INT < 29) return;
        new Thread(() -> {
            Bitmap bmp = null;
            try { bmp = getContentResolver().loadThumbnail(t.uri, new Size(512, 512), null); }
            catch (Exception ignored) {}
            if (bmp != null) {
                final Bitmap fb = bmp;
                handler.post(() -> {
                    if (key.equals(artworkKey)) {
                        artwork = fb;
                        updateNotificationAndSession();
                    }
                });
            }
        }).start();
    }
}
