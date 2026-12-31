package fr.sawsietradio;

import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;

public class MainActivity extends AppCompatActivity {
    private static final int BG = Color.rgb(16, 19, 27);
    private static final int CARD = Color.rgb(27, 32, 43);
    private static final int GREEN = Color.rgb(32, 214, 161);
    private static final int MUTED = Color.rgb(157, 167, 184);

    private final List<RadioStation> stations = new ArrayList<>();
    private final List<String> favorites = new ArrayList<>();
    private LinearLayout stationContainer;
    private TextView nowPlaying;
    private TextView playPause;
    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;
    private SharedPreferences preferences;

    private static class RadioStation {
        String name;
        String url;
        RadioStation(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        preferences = getSharedPreferences("sawsiet_radio", MODE_PRIVATE);
        loadStations();
        loadFavorites();
        buildScreen();
        connectPlayback();
    }

    private void connectPlayback() {
        SessionToken token = new SessionToken(this,
                new ComponentName(this, RadioPlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
                updatePlaybackLabel();
            } catch (ExecutionException | InterruptedException e) {
                Toast.makeText(this, "Impossible de démarrer le lecteur", Toast.LENGTH_LONG).show();
            }
        }, getMainExecutor());
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(22), dp(20), dp(14));
        root.setBackgroundColor(BG);

        TextView brand = new TextView(this);
        brand.setText("SawSietRadio");
        brand.setTextColor(Color.WHITE);
        brand.setTextSize(27);
        brand.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(brand);

        TextView subtitle = new TextView(this);
        subtitle.setText("RADIOS MAROCAINES • EN DIRECT");
        subtitle.setTextColor(GREEN);
        subtitle.setTextSize(11);
        subtitle.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(-1, -2);
        subParams.topMargin = dp(5);
        subParams.bottomMargin = dp(18);
        root.addView(subtitle, subParams);

        LinearLayout playerCard = new LinearLayout(this);
        playerCard.setOrientation(LinearLayout.VERTICAL);
        playerCard.setPadding(dp(17), dp(15), dp(17), dp(15));
        playerCard.setBackground(round(CARD, 18));
        TextView small = new TextView(this);
        small.setText("EN COURS D'ÉCOUTE");
        small.setTextColor(GREEN);
        small.setTextSize(10);
        small.setTypeface(null, Typeface.BOLD);
        playerCard.addView(small);

        nowPlaying = new TextView(this);
        nowPlaying.setText("Choisis une radio");
        nowPlaying.setTextColor(Color.WHITE);
        nowPlaying.setTextSize(19);
        nowPlaying.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-1, -2);
        np.topMargin = dp(8);
        playerCard.addView(nowPlaying, np);

        playPause = new TextView(this);
        playPause.setText("▶  Lecture");
        playPause.setTextColor(BG);
        playPause.setTextSize(15);
        playPause.setTypeface(null, Typeface.BOLD);
        playPause.setGravity(Gravity.CENTER);
        playPause.setBackground(round(GREEN, 30));
        playPause.setPadding(dp(18), dp(11), dp(18), dp(11));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.topMargin = dp(14);
        playerCard.addView(playPause, pp);
        playPause.setOnClickListener(v -> togglePlayback());

        TextView volumeLabel = new TextView(this);
        volumeLabel.setText("VOLUME");
        volumeLabel.setTextColor(MUTED);
        volumeLabel.setTextSize(10);
        LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(-1, -2);
        vl.topMargin = dp(14);
        playerCard.addView(volumeLabel, vl);
        SeekBar volume = new SeekBar(this);
        volume.setMax(100);
        volume.setProgress(75);
        volume.setProgressTintList(android.content.res.ColorStateList.valueOf(GREEN));
        volume.setThumbTintList(android.content.res.ColorStateList.valueOf(GREEN));
        playerCard.addView(volume);
        volume.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user && controller != null) controller.setVolume(value / 100f);
            }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        root.addView(playerCard);

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setPadding(0, dp(20), 0, dp(10));
        TextView listTitle = new TextView(this);
        listTitle.setText("Mes radios");
        listTitle.setTextColor(Color.WHITE);
        listTitle.setTextSize(19);
        listTitle.setTypeface(null, Typeface.BOLD);
        heading.addView(listTitle, new LinearLayout.LayoutParams(0, -2, 1));
        Button add = new Button(this);
        add.setText("+ Ajouter");
        add.setTextColor(BG);
        add.setAllCaps(false);
        add.setBackgroundTintList(android.content.res.ColorStateList.valueOf(GREEN));
        heading.addView(add);
        add.setOnClickListener(v -> showAddDialog());
        root.addView(heading);

        ScrollView scroll = new ScrollView(this);
        stationContainer = new LinearLayout(this);
        stationContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(stationContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        renderStations();
    }

    private void renderStations() {
        stationContainer.removeAllViews();
        for (RadioStation station : stations) {
            LinearLayout card = new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(14), dp(12), dp(10), dp(12));
            card.setBackground(round(CARD, 15));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
            cp.bottomMargin = dp(9);
            stationContainer.addView(card, cp);

            TextView symbol = new TextView(this);
            symbol.setText("♫");
            symbol.setTextColor(GREEN);
            symbol.setTextSize(23);
            symbol.setGravity(Gravity.CENTER);
            symbol.setBackground(round(Color.rgb(37, 54, 57), 12));
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(dp(44), dp(44));
            card.addView(symbol, sp);

            TextView name = new TextView(this);
            name.setText(station.name);
            name.setTextColor(Color.WHITE);
            name.setTextSize(15);
            name.setTypeface(null, Typeface.BOLD);
            name.setGravity(Gravity.CENTER_VERTICAL);
            name.setPadding(dp(12), 0, dp(4), 0);
            card.addView(name, new LinearLayout.LayoutParams(0, -1, 1));
            name.setOnClickListener(v -> playStation(station));

            TextView fav = new TextView(this);
            boolean isFavorite = favorites.contains(station.url);
            fav.setText(isFavorite ? "♥" : "♡");
            fav.setTextColor(isFavorite ? GREEN : MUTED);
            fav.setTextSize(25);
            fav.setGravity(Gravity.CENTER);
            card.addView(fav, new LinearLayout.LayoutParams(dp(42), dp(48)));
            fav.setOnClickListener(v -> {
                if (favorites.contains(station.url)) favorites.remove(station.url);
                else favorites.add(station.url);
                saveFavorites();
                renderStations();
            });
            card.setOnClickListener(v -> playStation(station));
        }
    }

    private void playStation(RadioStation station) {
        if (controller == null) {
            Toast.makeText(this, "Le lecteur démarre, réessaie dans un instant", Toast.LENGTH_SHORT).show();
            return;
        }
        MediaMetadata metadata = new MediaMetadata.Builder().setTitle(station.name)
                .setArtist("SawSietRadio").build();
        MediaItem item = new MediaItem.Builder().setUri(Uri.parse(station.url))
                .setMediaMetadata(metadata).build();
        controller.setMediaItem(item);
        controller.prepare();
        controller.play();
        nowPlaying.setText(station.name);
        playPause.setText("Ⅱ  Pause");
    }

    private void togglePlayback() {
        if (controller == null) return;
        if (controller.isPlaying()) {
            controller.pause();
            playPause.setText("▶  Lecture");
        } else {
            controller.play();
            playPause.setText("Ⅱ  Pause");
        }
    }

    private void updatePlaybackLabel() {
        if (controller != null && controller.isPlaying()) playPause.setText("Ⅱ  Pause");
    }

    private void showAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(8), dp(4), dp(8), 0);
        EditText name = new EditText(this);
        name.setSingleLine(true);
        name.setHint("Nom de la radio");
        form.addView(name);
        EditText url = new EditText(this);
        url.setSingleLine(true);
        url.setHint("URL du flux audio (https://...)");
        url.setInputType( android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(url);
        new AlertDialog.Builder(this).setTitle("Ajouter une radio")
                .setView(form).setNegativeButton("Annuler", null)
                .setPositiveButton("Enregistrer", (dialog, which) -> {
                    String n = name.getText().toString().trim();
                    String u = url.getText().toString().trim();
                    if (n.isEmpty() || !(u.startsWith("https://") || u.startsWith("http://"))) {
                        Toast.makeText(this, "Entre un nom et une URL valide", Toast.LENGTH_LONG).show();
                        return;
                    }
                    stations.add(new RadioStation(n, u));
                    saveStations();
                    renderStations();
                }).show();
    }

    private void loadStations() {
        stations.add(new RadioStation("Hit Radio", "https://hitradio-maroc.ice.infomaniak.ch/hitradio-maroc-128.mp3"));
        stations.add(new RadioStation("MFM Radio", "https://mfmradio.ice.infomaniak.ch/mfmradio-64.mp3"));
        stations.add(new RadioStation("Chada FM", "https://chadafm.ice.infomaniak.ch/chadafm-64.mp3"));
        stations.add(new RadioStation("Radio 2M", "https://radio2m.ice.infomaniak.ch/radio2m-64.mp3"));
        try {
            JSONArray array = new JSONArray(preferences.getString("custom_radios", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                stations.add(new RadioStation(obj.getString("name"), obj.getString("url")));
            }
        } catch (Exception ignored) { }
    }

    private void saveStations() {
        JSONArray array = new JSONArray();
        for (int i = 4; i < stations.size(); i++) {
            try {
                JSONObject obj = new JSONObject();
                obj.put("name", stations.get(i).name);
                obj.put("url", stations.get(i).url);
                array.put(obj);
            } catch (Exception ignored) { }
        }
        preferences.edit().putString("custom_radios", array.toString()).apply();
    }

    private void loadFavorites() {
        String saved = preferences.getString("favorites", "");
        if (!saved.isEmpty()) {
            for (String url : saved.split("\\n")) if (!url.isEmpty()) favorites.add(url);
        }
    }

    private void saveFavorites() {
        StringBuilder value = new StringBuilder();
        for (String url : favorites) value.append(url).append("\\n");
        preferences.edit().putString("favorites", value.toString()).apply();
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    @Override
    protected void onDestroy() {
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        controller = null;
        super.onDestroy();
    }
}