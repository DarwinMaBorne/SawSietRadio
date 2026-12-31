package fr.sawsietradio;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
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

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.rgb(10,14,23));
        getWindow().setNavigationBarColor(Color.rgb(10,14,23));
        String url=getIntent().getStringExtra("stream_url");
        String title=getIntent().getStringExtra("stream_title");
        if(url==null||url.trim().isEmpty()) { finish(); return; }

        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(10,14,23));
        root.setPadding(dp(12),dp(12),dp(12),dp(12));

        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView back=new TextView(this);
        back.setText("‹");
        back.setTextSize(32);
        back.setTextColor(Color.WHITE);
        back.setGravity(Gravity.CENTER);
        header.addView(back,new LinearLayout.LayoutParams(dp(48),dp(48)));
        back.setOnClickListener(v->finish());
        TextView heading=new TextView(this);
        heading.setText(title==null?"M3U":title);
        heading.setTextColor(Color.WHITE);
        heading.setTextSize(17);
        heading.setMaxLines(2);
        heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
        header.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        root.addView(header);

        FrameLayout frame=new FrameLayout(this);
        frame.setBackgroundColor(Color.BLACK);
        PlayerView playerView=new PlayerView(this);
        playerView.setUseController(true);
        playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        frame.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
        audioMessage=new TextView(this);
        audioMessage.setText("♫\nFLUX AUDIO • LECTURE EN COURS");
        audioMessage.setTextColor(Color.WHITE);
        audioMessage.setTextSize(15);
        audioMessage.setGravity(Gravity.CENTER);
        audioMessage.setBackgroundColor(Color.rgb(20,27,40));
        FrameLayout.LayoutParams overlay=new FrameLayout.LayoutParams(-1,-1);
        frame.addView(audioMessage,overlay);
        root.addView(frame,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint=new TextView(this);
        hint.setText("Les flux vidéo s’affichent automatiquement. Les flux audio restent en lecture audio.");
        hint.setTextColor(Color.rgb(145,158,178));
        hint.setTextSize(11);
        hint.setPadding(dp(4),dp(12),dp(4),dp(4));
        root.addView(hint);
        setContentView(root);

        player=new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        player.addListener(new Player.Listener() {
            @Override public void onTracksChanged(Tracks tracks) {
                boolean hasVideo=false;
                for(Tracks.Group group:tracks.getGroups()) {
                    if(group.getType()==C.TRACK_TYPE_VIDEO && group.isSupported()) { hasVideo=true; break; }
                }
                audioMessage.setVisibility(hasVideo?View.GONE:View.VISIBLE);
            }
            @Override public void onPlaybackStateChanged(int playbackState) {
                if(playbackState==Player.STATE_BUFFERING) audioMessage.setText("Chargement du flux…");
                else if(playbackState==Player.STATE_READY && audioMessage.getVisibility()==View.VISIBLE)
                    audioMessage.setText("♫\nFLUX AUDIO • LECTURE EN COURS");
            }
        });
        player.setMediaItem(MediaItem.fromUri(url));
        player.prepare();
        player.play();
    }

    private int dp(int value) { return (int)(value*getResources().getDisplayMetrics().density+0.5f); }

    @Override protected void onStop() {
        super.onStop();
        if(player!=null) player.pause();
    }

    @Override protected void onDestroy() {
        if(player!=null) { player.release(); player=null; }
        super.onDestroy();
    }
}
