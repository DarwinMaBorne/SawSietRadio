package fr.sawsietradio;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;

public class M3uPlayerActivity extends Activity {
    private ExoPlayer player;
    private TextView audioMessage;
    private View rootView;

    private void hideSystemUi() {
        Window window = getWindow();
        window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        View decor = window.getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        );
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);
        hideSystemUi();

        String url = getIntent().getStringExtra("stream_url");
        if (url == null || url.trim().isEmpty()) { finish(); return; }

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        rootView = frame;

        PlayerView playerView = new PlayerView(this);
        playerView.setUseController(true);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        playerView.setControllerAutoShow(true);
        playerView.setControllerHideOnTouch(true);
        frame.addView(playerView, new FrameLayout.LayoutParams(-1, -1));

        audioMessage = new TextView(this);
        audioMessage.setText("♫\\nFLUX AUDIO • LECTURE EN COURS");
        audioMessage.setTextColor(Color.WHITE);
        audioMessage.setTextSize(15);
        audioMessage.setGravity(Gravity.CENTER);
        audioMessage.setBackgroundColor(Color.rgb(20, 27, 40));
        frame.addView(audioMessage, new FrameLayout.LayoutParams(-1, -1));

        setContentView(frame);

        player = new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onTracksChanged(Tracks tracks) {
                boolean hasVideo = false;
                for (Tracks.Group group : tracks.getGroups()) {
                    if (group.getType() == C.TRACK_TYPE_VIDEO && group.isSupported()) {
                        hasVideo = true;
                        break;
                    }
                }
                audioMessage.setVisibility(hasVideo ? View.GONE : View.VISIBLE);
            }

            @Override public void onPlaybackStateChanged(int playbackState) {
                if (playbackState == Player.STATE_BUFFERING) {
                    audioMessage.setText("Chargement du flux…");
                } else if (playbackState == Player.STATE_READY && audioMessage.getVisibility() == View.VISIBLE) {
                    audioMessage.setText("♫\\nFLUX AUDIO • LECTURE EN COURS");
                }
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare();
        player.play();
    }

    @Override protected void onResume() {
        super.onResume();
        hideSystemUi();
        if (player != null) player.play();
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override protected void onStop() {
        super.onStop();
        if (player != null) player.pause();
    }

    @Override protected void onDestroy() {
        if (player != null) { player.release(); player = null; }
        super.onDestroy();
    }
}
