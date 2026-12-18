package app.tide.player;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

/** Keeps music playing in the background and shows the media notification and lock-screen controls. */
public class PlaybackService extends Service {
    static final String ACT_UPDATE = "app.tide.player.UPDATE";
    static final String CHANNEL = "playback";
    static final int NOTIF_ID = 1;
    static final int FLAG_IMMUTABLE = 0x04000000;

    MediaSession session;
    PowerManager.WakeLock wake;
    Bitmap art;
    boolean playing;
    String title = "Tide", artist = "", album = "";
    long dur, pos;

    @Override
    public IBinder onBind(Intent i) { return null; }

    @Override
    public void onCreate() {
        super.onCreate();
        art = BitmapFactory.decodeResource(getResources(), R.mipmap.ic_launcher);
        wake = ((PowerManager) getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tide:playback");
        wake.setReferenceCounted(false);

        session = new MediaSession(this, "Tide");
        session.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS | MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS);
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { send("play"); }
            @Override public void onPause() { send("pause"); }
            @Override public void onStop() { send("pause"); }
            @Override public void onSkipToNext() { send("next"); }
            @Override public void onSkipToPrevious() { send("prev"); }
            @Override public void onSeekTo(long p) { send("seek:" + p); }
        });
        session.setSessionActivity(openApp());
        session.setActive(true);

        if (Build.VERSION.SDK_INT >= 26) {
            try { // NotificationChannel (Android 8+), created by reflection so the app builds against older SDKs
                Class<?> ch = Class.forName("android.app.NotificationChannel");
                Object c = ch.getConstructor(String.class, CharSequence.class, int.class)
                        .newInstance(CHANNEL, "Music playback", 2 /* IMPORTANCE_LOW: no sound */);
                ch.getMethod("setShowBadge", boolean.class).invoke(c, false);
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                NotificationManager.class.getMethod("createNotificationChannel", ch).invoke(nm, c);
            } catch (Exception e) { /* notification may not show */ }
        }
    }

    static void send(String c) {
        MainActivity a = MainActivity.instance;
        if (a != null) a.cmd(c);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        String act = i == null ? null : i.getAction();
        if (ACT_UPDATE.equals(act)) {
            playing = i.getBooleanExtra("playing", false);
            title = nz(i.getStringExtra("title"), "Tide");
            artist = nz(i.getStringExtra("artist"), "");
            album = nz(i.getStringExtra("album"), "");
            dur = i.getLongExtra("dur", 0);
            pos = i.getLongExtra("pos", 0);
            update();
        } else if ("close".equals(act)) {
            send("pause");
            stopForeground(true);
            stopSelf();
        } else if (act != null) {
            send(act);
        }
        return START_NOT_STICKY;
    }

    static String nz(String s, String d) { return s == null || s.length() == 0 ? d : s; }

    PendingIntent openApp() {
        Intent launch = new Intent(this, MainActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(this, 0, launch, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    PendingIntent action(String a, int code) {
        Intent i = new Intent(this, PlaybackService.class);
        i.setAction(a);
        return PendingIntent.getService(this, code, i, FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    void update() {
        session.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, dur)
                .putBitmap(MediaMetadata.METADATA_KEY_ART, art)
                .build());
        session.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                        | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_SEEK_TO)
                .setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, pos, playing ? 1f : 0f)
                .build());

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, CHANNEL);
            } catch (Exception e) {
                b = new Notification.Builder(this);
            }
        } else {
            b = new Notification.Builder(this);
        }
        b.setSmallIcon(R.drawable.ic_stat)
                .setLargeIcon(art)
                .setContentTitle(title)
                .setContentText(artist)
                .setSubText(album)
                .setContentIntent(openApp())
                .setDeleteIntent(action("close", 9))
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setShowWhen(false)
                .setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(R.drawable.ic_prev, "Previous", action("prev", 1)).build())
                .addAction(new Notification.Action.Builder(playing ? R.drawable.ic_pause : R.drawable.ic_play,
                        playing ? "Pause" : "Play", action("toggle", 2)).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_next, "Next", action("next", 3)).build())
                .addAction(new Notification.Action.Builder(R.drawable.ic_close, "Close", action("close", 4)).build())
                .setStyle(new Notification.MediaStyle()
                        .setMediaSession(session.getSessionToken())
                        .setShowActionsInCompactView(0, 1, 2));

        try {
            startForeground(NOTIF_ID, b.build());
        } catch (Exception e) {
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(NOTIF_ID, b.build());
        }
        if (playing) wake.acquire(6 * 60 * 60 * 1000L);
        else if (wake.isHeld()) wake.release();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        if (wake != null && wake.isHeld()) wake.release();
        if (session != null) session.release();
        super.onDestroy();
    }
}
