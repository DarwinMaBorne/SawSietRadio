package fr.sawsietradio;

import android.app.AlertDialog;
import android.Manifest;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.os.Build;
import android.provider.MediaStore;
import android.widget.ListView;
import android.widget.ArrayAdapter;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.content.ComponentName;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionToken;

import com.google.common.util.concurrent.ListenableFuture;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final int BG = Color.rgb(10, 14, 23);
    private static final int CARD = Color.rgb(23, 30, 43);
    private static final int CARD2 = Color.rgb(30, 40, 55);
    private static final int GREEN = Color.rgb(39, 224, 166);
    private static final int WHITE = Color.rgb(245, 248, 252);
    private static final int MUTED = Color.rgb(145, 158, 178);
    private static final int BORDER = Color.rgb(43, 54, 70);
    private final ExecutorService logoExecutor = Executors.newFixedThreadPool(3);

    private static final String[][] DEFAULT_STATIONS = {
        {"Hit Radio", "https://hitradio-maroc.ice.infomaniak.ch/hitradio-maroc-128.mp3"},
        {"MFM Radio", "https://a5.asurahosting.com:7980/radio.mp3"},
        {"Chada FM", "https://edge16.vedge.infomaniak.com/livecast/ik:chadatv/manifest.m3u8"},
        {"Radio 2M", "https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/radio_2m/radio_hls_ts_hy217612tge1f21j83/radio_2m-mp4a_130400_qad=1.m3u8"},
        {"Radio Aswat", "https://broadcast.ice.infomaniak.ch/aswat-high.mp3"}
    };

    private final List<RadioStation> stations = new ArrayList<>();
    private final List<String> favorites = new ArrayList<>();
    private LinearLayout stationContainer;
    private TextView nowPlaying, playPause, playbackStatus, stationCount, pageTitle, pageAction;
    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;
    private SharedPreferences preferences;
    private static final int PICK_M3U_FILE = 731;
    private static final int REQUEST_AUDIO_PERMISSION = 732;
    private final List<MusicTrack> musicTracks = new ArrayList<>();
    private boolean musicCacheLoaded = false;
    private LinearLayout m3uResultsContainer, musicResultsContainer;
    private TextView m3uCountView, musicCountView;
    private int m3uVisibleLimit = 100, musicVisibleLimit = 100;
    private String currentM3uQuery = "", currentMusicQuery = "";
    private List<RadioStation> currentM3uChannels = new ArrayList<>();
    private List<MusicTrack> currentMusicTracks = new ArrayList<>();
    private static class MusicTrack {
        Uri uri; String title, artist, album, folder;
        MusicTrack(Uri uri, String title, String artist, String album, String folder) { this.uri=uri; this.title=title; this.artist=artist; this.album=album; this.folder=folder; }
    }

    private static class RadioStation {
        String name, url, group;
        RadioStation(String name, String url) { this(name, url, "RADIO"); }
        RadioStation(String name, String url, String group) { this.name=name; this.url=url; this.group=group==null||group.trim().isEmpty()?"Autres":group.trim(); }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        preferences = getSharedPreferences("sawsiet_radio", MODE_PRIVATE);
        loadStations();
        loadFavorites();
        buildScreen();
        connectPlayback();
    }

    private void connectPlayback() {
        SessionToken token = new SessionToken(this, new ComponentName(this, RadioPlaybackService.class));
        controllerFuture = new MediaController.Builder(this, token).buildAsync();
        controllerFuture.addListener(() -> {
            try {
                controller = controllerFuture.get();
                controller.addListener(new Player.Listener() {
                    @Override public void onIsPlayingChanged(boolean playing) {
                        playPause.setText(playing ? "Ⅱ" : "▶");
                        if (playing && playbackStatus.getText().toString().equals("PRÊT À ÉCOUTER")) playbackStatus.setText("EN COURS DE LECTURE");
                    }
                    @Override public void onMediaItemTransition(MediaItem item, int reason) {
                        if(item!=null && item.mediaMetadata.title!=null) nowPlaying.setText(item.mediaMetadata.title.toString());
                    }
                    @Override public void onPlayerError(PlaybackException error) {
                        playbackStatus.setText("ERREUR DE LECTURE");
                        playPause.setText("▶");
                        Toast.makeText(MainActivity.this,
                            "Flux indisponible : " + error.getErrorCodeName(), Toast.LENGTH_LONG).show();
                    }
                });
                if (controller.isPlaying()) {
                    playPause.setText("Ⅱ");
                    playbackStatus.setText("EN DIRECT • CONNECTÉ");
                }
            } catch (ExecutionException | InterruptedException e) {
                playbackStatus.setText("LECTEUR INDISPONIBLE");
                Toast.makeText(this, "Impossible de démarrer le lecteur", Toast.LENGTH_LONG).show();
            }
        }, getMainExecutor());
    }

    private void buildScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(8));
        root.setBackgroundColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (Build.VERSION.SDK_INT >= 26) getWindow().getDecorView().setSystemUiVisibility(0);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottomInset = insets.getSystemWindowInsetBottom();
            view.setPadding(dp(20), dp(18), dp(20), dp(8) + bottomInset);
            return insets;
        });

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand = text("SawSietRadio", 27, WHITE, true);
        header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        TextView youtubeTop = text("▶ YT", 10, WHITE, true);
        youtubeTop.setPadding(dp(9), dp(7), dp(9), dp(7));
        youtubeTop.setBackground(borderedRound(CARD, BORDER, 12));
        youtubeTop.setOnClickListener(v -> showYouTubeDialog());
        LinearLayout.LayoutParams ytp = params(-2, -2); ytp.rightMargin = dp(7); header.addView(youtubeTop, ytp);
        TextView country = text("🇲🇦  MAROC", 10, GREEN, true);
        country.setPadding(dp(11), dp(7), dp(11), dp(7));
        country.setBackground(round(CARD2, 30));
        header.addView(country);
        root.addView(header);

        TextView tagline = text("VOTRE MUSIQUE. VOTRE RADIO. PARTOUT.", 9, MUTED, true);
        tagline.setLetterSpacing(0.12f);
        LinearLayout.LayoutParams tagp = params(-1, -2);
        tagp.topMargin = dp(5); tagp.bottomMargin = dp(18);
        root.addView(tagline, tagp);

        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        pageTitle = text("Mes radios", 20, WHITE, true);
        heading.addView(pageTitle, new LinearLayout.LayoutParams(0, -2, 1));
        stationCount = text(stations.size() + " RADIOS", 9, GREEN, true);
        stationCount.setLetterSpacing(0.08f);
        heading.addView(stationCount);
        pageAction = actionButton("+", false);
        LinearLayout.LayoutParams arp = params(dp(42), dp(38)); arp.leftMargin = dp(8);
        heading.addView(pageAction, arp);
        pageAction.setOnClickListener(v -> showAddDialog());
        LinearLayout.LayoutParams hp = params(-1, -2);
        hp.bottomMargin = dp(11);
        root.addView(heading, hp);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setFillViewport(false);
        stationContainer = new LinearLayout(this);
        stationContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(stationContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // Compact persistent player above the bottom navigation.
        LinearLayout miniPlayer = new LinearLayout(this);
        miniPlayer.setGravity(Gravity.CENTER_VERTICAL);
        miniPlayer.setPadding(dp(14), dp(8), dp(12), dp(8));
        miniPlayer.setBackground(round(Color.rgb(48, 34, 83), 16));
        miniPlayer.setMinimumHeight(dp(70));
        LinearLayout miniInfo = new LinearLayout(this);
        miniInfo.setOrientation(LinearLayout.VERTICAL);
        miniInfo.setGravity(Gravity.CENTER_VERTICAL);
        nowPlaying = text("Aucune lecture", 13, WHITE, true);
        nowPlaying.setSingleLine(true);
        nowPlaying.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniInfo.addView(nowPlaying);
        playbackStatus = text("PRÊT À ÉCOUTER", 10, MUTED, false);
        playbackStatus.setSingleLine(true);
        playbackStatus.setEllipsize(android.text.TextUtils.TruncateAt.END);
        miniInfo.addView(playbackStatus);
        miniPlayer.addView(miniInfo, new LinearLayout.LayoutParams(0, dp(48), 1));
        playPause = text("▶", 22, WHITE, true);
        playPause.setGravity(Gravity.CENTER);
        playPause.setIncludeFontPadding(false);
        playPause.setBackground(round(CARD2, 30));
        miniPlayer.addView(playPause, params(dp(50), dp(50)));
        playPause.setOnClickListener(v -> togglePlayback());
        LinearLayout.LayoutParams miniParams = params(-1, dp(72));
        miniParams.topMargin = dp(7);
        root.addView(miniPlayer, miniParams);

        LinearLayout bottomNav = new LinearLayout(this);
        bottomNav.setGravity(Gravity.CENTER);
        bottomNav.setPadding(0, dp(4), 0, dp(4));
        bottomNav.setBackgroundColor(BG);
        bottomNav.setElevation(dp(8));
        TextView musicTab = navButton("♫", "Lecteur", false);
        TextView radioTab = navButton("◖))", "Radio", true);
        TextView m3uTab = navButton("☷", "M3U", false);
        bottomNav.addView(musicTab, new LinearLayout.LayoutParams(0, dp(66), 1));
        bottomNav.addView(radioTab, new LinearLayout.LayoutParams(0, dp(66), 1));
        bottomNav.addView(m3uTab, new LinearLayout.LayoutParams(0, dp(66), 1));
        musicTab.setOnClickListener(v -> { setNavSelection(musicTab, radioTab, m3uTab); openMusicLibrary(); });
        radioTab.setOnClickListener(v -> { setNavSelection(radioTab, musicTab, m3uTab); renderStations(); });
        m3uTab.setOnClickListener(v -> { setNavSelection(m3uTab, musicTab, radioTab); showM3uPage(); });
        root.addView(bottomNav, params(-1, dp(60)));

        setContentView(root);
        renderStations();
    }

    private TextView navButton(String symbol, String label, boolean selected) {
        TextView button = text(symbol + "\n" + label, 13, selected ? GREEN : WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setIncludeFontPadding(false);
        button.setLineSpacing(dp(3), 1.0f);
        button.setPadding(dp(3), dp(5), dp(3), dp(5));
        button.setMinHeight(dp(56));
        button.setBackground(borderedRound(selected ? Color.rgb(31, 48, 55) : BG,
                selected ? GREEN : BG, 14));
        button.setClickable(true);
        return button;
    }

    private void setNavSelection(TextView selected, TextView other1, TextView other2) {
        selected.setTextColor(GREEN);
        selected.setBackground(borderedRound(Color.rgb(31, 48, 55), GREEN, 12));
        other1.setTextColor(WHITE);
        other1.setBackground(round(BG, 12));
        other2.setTextColor(WHITE);
        other2.setBackground(round(BG, 12));
    }

    private TextView actionButton(String label, boolean primary) {
        TextView button = text(label, 10, primary ? BG : WHITE, true);
        button.setGravity(Gravity.CENTER);
        button.setPadding(dp(8), 0, dp(8), 0);
        button.setBackground(primary ? round(GREEN, 14) : borderedRound(CARD, BORDER, 14));
        return button;
    }

    private void renderStations() {
        stationContainer.removeAllViews();
        pageTitle.setText("Mes radios");
        stationCount.setVisibility(android.view.View.VISIBLE);
        stationCount.setText(stations.size() + " RADIOS");
        pageAction.setText("+");
        pageAction.setVisibility(android.view.View.VISIBLE);
        pageAction.setOnClickListener(v -> showAddDialog());
        for (RadioStation station : stations) {
            if (!"RADIO".equals(station.group)) continue;
            LinearLayout card = new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(10), dp(10), dp(10));
            card.setBackground(borderedRound(CARD, BORDER, 18));
            LinearLayout.LayoutParams cp = params(-1, dp(78));
            cp.bottomMargin = dp(9);
            stationContainer.addView(card, cp);

            ImageView logo = new ImageView(this);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            logo.setPadding(dp(4), dp(4), dp(4), dp(4));
            logo.setBackground(round(Color.WHITE, 13));
            String logoUrl = stationLogoUrl(station.name);
            if (logoUrl != null) {
                logo.setContentDescription("Logo " + station.name);
                loadStationLogo(logoUrl, logo);
            } else {
                TextView fallback = text(station.name.substring(0, 1).toUpperCase(), 22, GREEN, true);
                fallback.setGravity(Gravity.CENTER);
                fallback.setBackground(round(CARD2, 13));
                card.addView(fallback, params(dp(52), dp(52)));
            }
            if (logoUrl != null) card.addView(logo, params(dp(56), dp(56)));

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setGravity(Gravity.CENTER_VERTICAL);
            info.setPadding(dp(12), 0, dp(3), 0);
            card.addView(info, new LinearLayout.LayoutParams(0, -1, 1));
            info.addView(text(station.name, 14, WHITE, true));
            TextView sub = text("RADIO MAROCAINE  •  EN DIRECT", 8, MUTED, true);
            sub.setLetterSpacing(0.04f);
            LinearLayout.LayoutParams subp = params(-1, -2); subp.topMargin = dp(5);
            info.addView(sub, subp);

            TextView fav = text(favorites.contains(station.url) ? "♥" : "♡", 22,
                    favorites.contains(station.url) ? GREEN : MUTED, false);
            fav.setGravity(Gravity.CENTER);
            card.addView(fav, params(dp(34), dp(48)));
            fav.setOnClickListener(v -> {
                if (favorites.contains(station.url)) favorites.remove(station.url);
                else favorites.add(station.url);
                saveFavorites(); renderStations();
            });
            TextView play = text("▶", 14, GREEN, true);
            play.setGravity(Gravity.CENTER);
            card.addView(play, params(dp(32), dp(48)));
            card.setOnClickListener(v -> playStation(station));
            info.setOnClickListener(v -> playStation(station));
            logo.setOnClickListener(v -> playStation(station));
            play.setOnClickListener(v -> playStation(station));
        }
    }

    private String stationLogoUrl(String name) {
        String n = name.toLowerCase(java.util.Locale.ROOT);
        if (n.contains("hit radio")) return "https://www.haca.ma/sites/default/files/upload/images/logohitradio.jpg";
        if (n.contains("mfm")) return "https://www.haca.ma/sites/default/files/upload/images/mfm%20souss.jpg";
        if (n.contains("chada")) return "https://www.haca.ma/sites/default/files/upload/images/LogoCHADAFM.jpg";
        if (n.contains("aswat")) return "https://www.haca.ma/sites/default/files/upload/logo-aswat-HD-1111.jpg";
        if (n.contains("2m")) return "https://www.haca.ma/sites/default/files/upload/images/RADIO%202M.jpg";
        return null;
    }

    private void loadStationLogo(String address, ImageView target) {
        target.setTag(address);
        logoExecutor.execute(() -> {
            try {
                java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new URL(address).openConnection();
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(10000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", "SawSietRadio/1.6");
                Bitmap bitmap;
                try (InputStream input = connection.getInputStream()) {
                    bitmap = BitmapFactory.decodeStream(input);
                } finally {
                    connection.disconnect();
                }
                if (bitmap != null) runOnUiThread(() -> {
                    if (address.equals(target.getTag())) target.setImageBitmap(bitmap);
                });
            } catch (Exception ignored) {}
        });
    }

    private void playStation(RadioStation station) {
        if (controller == null) {
            Toast.makeText(this, "Le lecteur démarre, réessaie dans un instant", Toast.LENGTH_SHORT).show();
            return;
        }
        nowPlaying.setText(station.name);
        playbackStatus.setText("CONNEXION AU FLUX…");
        playPause.setText("…");
        List<RadioStation> radioQueue = new ArrayList<>();
        for (RadioStation item : stations) if ("RADIO".equals(item.group)) radioQueue.add(item);
        List<MediaItem> mediaItems = new ArrayList<>(); int selected = 0;
        for (int i=0;i<radioQueue.size();i++) {
            RadioStation item=radioQueue.get(i);
            if (item.url.equals(station.url)) selected=i;
            MediaMetadata metadata=new MediaMetadata.Builder().setTitle(item.name).setArtist("SawSietRadio").build();
            mediaItems.add(new MediaItem.Builder().setUri(Uri.parse(item.url)).setMediaMetadata(metadata).build());
        }
        if(mediaItems.isEmpty()) return;
        controller.setMediaItems(mediaItems,selected,0L); controller.prepare(); controller.play();
    }
    private void playSingleStation(RadioStation station) {
        if (controller != null) controller.pause();
        android.content.Intent intent = new android.content.Intent(this, M3uPlayerActivity.class);
        intent.putExtra("stream_url", station.url);
        intent.putExtra("stream_title", station.name);
        intent.putExtra("stream_group", station.group);
        startActivity(intent);
    }

    private void togglePlayback() {
        if (controller == null) return;
        if (controller.isPlaying()) controller.pause();
        else if (controller.getMediaItemCount() > 0) controller.play();
        else if (!stations.isEmpty()) playStation(stations.get(0));
    }


    private boolean hasAudioPermission() {
        if (Build.VERSION.SDK_INT >= 33) return checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED;
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }
    private void openMusicLibrary() {
        if (!hasAudioPermission()) {
            requestPermissions(new String[]{Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_AUDIO : Manifest.permission.READ_EXTERNAL_STORAGE}, REQUEST_AUDIO_PERMISSION);
            return;
        }
        showMusicLibraryPage();
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO_PERMISSION) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) showMusicLibraryPage();
            else Toast.makeText(this, "Autorise l'accès aux fichiers audio pour scanner la musique.", Toast.LENGTH_LONG).show();
        }
    }
    private void showMusicLibraryPage() {
        if (!musicCacheLoaded) loadMusicCache();
        if (!musicTracks.isEmpty()) { renderMusicFolders(); return; }
        scanMusicLibrary();
    }
    private LinearLayout musicFolderContainer;

    private void renderMusicFolders() {
        stationContainer.removeAllViews();
        pageTitle.setText("Mes dossiers de musique");
        stationCount.setVisibility(android.view.View.VISIBLE);
        pageAction.setText("↻");
        pageAction.setVisibility(android.view.View.VISIBLE);
        pageAction.setOnClickListener(v -> {
            musicTracks.clear();
            musicCacheLoaded = true;
            preferences.edit().remove("music_cache").apply();
            scanMusicLibrary();
        });

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(WHITE);
        search.setHintTextColor(MUTED);
        search.setHint("Rechercher une chanson ou un artiste…");
        search.setPadding(dp(13),dp(8),dp(13),dp(8));
        search.setBackground(borderedRound(CARD,BORDER,13));
        LinearLayout.LayoutParams sp=params(-1,dp(48));sp.bottomMargin=dp(9);
        stationContainer.addView(search,sp);

        musicResultsContainer = new LinearLayout(this);
        musicResultsContainer.setOrientation(LinearLayout.VERTICAL);
        musicResultsContainer.setVisibility(android.view.View.GONE);
        stationContainer.addView(musicResultsContainer,params(-1,-2));

        musicFolderContainer = new LinearLayout(this);
        musicFolderContainer.setOrientation(LinearLayout.VERTICAL);
        stationContainer.addView(musicFolderContainer,params(-1,-2));

        Map<String,List<MusicTrack>> folders=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (MusicTrack track : musicTracks) {
            String folderName=displayMusicFolderName(track.folder);
            if (!folders.containsKey(folderName)) folders.put(folderName,new ArrayList<>());
            folders.get(folderName).add(track);
        }
        int total=musicTracks.size();
        stationCount.setText(folders.size()+" DOSSIERS • "+total+" TITRES");
        if (folders.isEmpty()) {
            musicFolderContainer.addView(text("Aucun dossier musical trouvé. Appuie sur ↻ pour scanner.",13,MUTED,false));
        } else {
            for (Map.Entry<String,List<MusicTrack>> entry : folders.entrySet()) {
                String folder=entry.getKey();
                List<MusicTrack> tracks=entry.getValue();
                LinearLayout card=new LinearLayout(this);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setPadding(dp(14),dp(12),dp(12),dp(12));
                card.setBackground(borderedRound(CARD,BORDER,16));
                LinearLayout.LayoutParams cp=params(-1,dp(72));cp.bottomMargin=dp(9);
                musicFolderContainer.addView(card,cp);
                TextView icon=text("▣",25,GREEN,true);icon.setGravity(Gravity.CENTER);
                card.addView(icon,params(dp(48),dp(48)));
                LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.setGravity(Gravity.CENTER_VERTICAL);
                info.setPadding(dp(12),0,dp(4),0);card.addView(info,new LinearLayout.LayoutParams(0,-1,1));
                info.addView(text(folder,14,WHITE,true));
                TextView sub=text(tracks.size()+" titres",9,MUTED,false);
                LinearLayout.LayoutParams subp=params(-1,-2);subp.topMargin=dp(4);info.addView(sub,subp);
                TextView arrow=text("›",28,MUTED,false);card.addView(arrow,params(dp(24),-2));
                card.setOnClickListener(v -> showFolderPlaylist(folder,tracks));
            }
        }
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int st,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int st,int before,int count) {
                currentMusicTracks = new ArrayList<>(musicTracks);
                currentMusicQuery = s.toString().trim();
                musicVisibleLimit = 100;
                boolean searching = !currentMusicQuery.isEmpty();
                musicFolderContainer.setVisibility(searching ? android.view.View.GONE : android.view.View.VISIBLE);
                musicResultsContainer.setVisibility(searching ? android.view.View.VISIBLE : android.view.View.GONE);
                if (searching) renderMusicSearchResults();
                else stationCount.setText(folders.size()+" DOSSIERS • "+total+" TITRES");
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });
    }
    private void scanMusicLibrary() {
        Toast.makeText(this, "Recherche des dossiers musicaux…", Toast.LENGTH_SHORT).show();
        ExecutorService scanner = Executors.newSingleThreadExecutor();
        scanner.execute(() -> {
            List<MusicTrack> found = new ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    for (String volume : MediaStore.getExternalVolumeNames(this))
                        queryMusicVolume(MediaStore.Audio.Media.getContentUri(volume), found, seen);
                } else queryMusicVolume(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, found, seen);
            } catch (Exception ignored) {}
            runOnUiThread(() -> { scanner.shutdown(); musicTracks.clear(); musicTracks.addAll(found); musicCacheLoaded=true; saveMusicCache(); renderMusicFolders(); Toast.makeText(this, found.size()+" titres mémorisés", Toast.LENGTH_SHORT).show(); });
        });
    }
    private void queryMusicVolume(Uri collection, List<MusicTrack> output, java.util.Set<String> seen) {
        String[] projection = Build.VERSION.SDK_INT >= 29
                ? new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.RELATIVE_PATH}
                : new String[]{MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DATA};
        try (Cursor cursor = getContentResolver().query(collection, projection, MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC")) {
            if (cursor == null) return;
            int idCol=cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID), titleCol=cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE);
            int artistCol=cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST), albumCol=cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM);
            int pathCol=cursor.getColumnIndex(Build.VERSION.SDK_INT >= 29 ? MediaStore.Audio.Media.RELATIVE_PATH : MediaStore.Audio.Media.DATA);
            while (cursor.moveToNext()) {
                Uri item=android.content.ContentUris.withAppendedId(collection,cursor.getLong(idCol));
                if (!seen.add(item.toString())) continue;
                String title=cursor.getString(titleCol), artist=cursor.getString(artistCol), album=cursor.getString(albumCol);
                String path=pathCol>=0?cursor.getString(pathCol):null;
                String folder=musicFolderName(path);
                output.add(new MusicTrack(item,title==null?"Titre inconnu":title,artist==null||artist.equals("<unknown>")?"Artiste inconnu":artist,album==null||album.equals("<unknown>")?"":album,folder));
            }
        } catch (Exception ignored) {}
    }
    private String musicFolderName(String path) {
        if(path==null||path.trim().isEmpty()) return "Musique";
        String p=path.replace("\\\\","/");
        while(p.endsWith("/")) p=p.substring(0,p.length()-1);
        if(Build.VERSION.SDK_INT < 29) {
            int slash=p.lastIndexOf("/"); if(slash>=0)p=p.substring(0,slash);
            int storage=p.indexOf("/storage/"); if(storage>=0)p=p.substring(storage+1);
        }
        return displayMusicFolderName(p);
    }

    // Hide the generic Music root and show the actual folder name.
    // Also normalizes old cached paths so users do not need to rescan.
    private String displayMusicFolderName(String path) {
        if(path==null||path.trim().isEmpty()) return "Musique";
        String p=path.replace("\\\\","/");
        while(p.startsWith("/")) p=p.substring(1);
        while(p.endsWith("/")) p=p.substring(0,p.length()-1);
        if(p.equalsIgnoreCase("Music") || p.equalsIgnoreCase("Musique")) return "Musique";
        if(p.regionMatches(true,0,"Music/",0,6)) p=p.substring(6);
        if(p.regionMatches(true,0,"Musique/",0,8)) p=p.substring(8);
        while(p.startsWith("/")) p=p.substring(1);
        while(p.endsWith("/")) p=p.substring(0,p.length()-1);
        return p.isEmpty()?"Musique":p;
    }
    private void loadMusicCache() {
        musicCacheLoaded=true;
        try {
            JSONArray a=new JSONArray(preferences.getString("music_cache","[]"));
            for(int i=0;i<a.length();i++) {
                JSONObject o=a.getJSONObject(i);
                musicTracks.add(new MusicTrack(Uri.parse(o.getString("uri")),o.getString("title"),o.optString("artist","Artiste inconnu"),o.optString("album",""),o.optString("folder","Musique")));
            }
        } catch(Exception ignored) {}
    }
    private void saveMusicCache() {
        JSONArray a=new JSONArray();
        try {
            for(MusicTrack t:musicTracks) {
                JSONObject o=new JSONObject();o.put("uri",t.uri.toString());o.put("title",t.title);o.put("artist",t.artist);o.put("album",t.album);o.put("folder",t.folder);a.put(o);
            }
            preferences.edit().putString("music_cache",a.toString()).apply();
        } catch(Exception ignored) {}
    }
    private void renderMusicDialog() {
        Map<String,List<MusicTrack>> folders=new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for(MusicTrack t:musicTracks) {
            if(!folders.containsKey(t.folder))folders.put(t.folder,new ArrayList<>());
            folders.get(t.folder).add(t);
        }
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(dp(12),dp(6),dp(12),dp(6));
        TextView count=text(musicTracks.size()+" TITRES • "+folders.size()+" DOSSIERS",10,GREEN,true);layout.addView(count);
        ListView list=new ListView(this);
        List<String> names=new ArrayList<>(folders.keySet());
        ArrayAdapter<String> adapter=new ArrayAdapter<String>(this,android.R.layout.simple_list_item_2,android.R.id.text1,names) {
            @Override public android.view.View getView(int position,android.view.View convertView,android.view.ViewGroup parent) {
                android.view.View row=super.getView(position,convertView,parent);
                TextView t1=row.findViewById(android.R.id.text1),t2=row.findViewById(android.R.id.text2);
                String name=getItem(position);t1.setText(name);t1.setTextColor(WHITE);t2.setText(folders.get(name).size()+" morceaux");t2.setTextColor(MUTED);return row;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemClickListener((p,v,pos,id)->showFolderPlaylist(names.get(pos),folders.get(names.get(pos))));
        layout.addView(list,new LinearLayout.LayoutParams(-1,dp(390)));
        if(names.isEmpty())layout.addView(text("Aucun dossier musical trouvé.",13,MUTED,false));
        new AlertDialog.Builder(this).setTitle("♫  Mes dossiers musicaux").setView(layout)
            .setPositiveButton("Fermer",null).setNeutralButton("Scanner à nouveau",(d,w)->{musicTracks.clear();preferences.edit().remove("music_cache").apply();scanMusicLibrary();}).show();
    }
    private void showFolderPlaylist(String folder,List<MusicTrack> tracks) {
        stationContainer.removeAllViews();
        pageTitle.setText(displayMusicFolderName(folder));
        pageAction.setVisibility(android.view.View.VISIBLE);
        pageAction.setText("‹");
        pageAction.setOnClickListener(v -> renderMusicFolders());
        stationCount.setVisibility(android.view.View.VISIBLE);
        currentMusicTracks = new ArrayList<>(tracks);
        currentMusicQuery = "";
        musicVisibleLimit = 100;

        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(WHITE);
        search.setHintTextColor(MUTED);
        search.setHint("Rechercher une chanson ou un artiste…");
        search.setCompoundDrawablePadding(dp(8));
        search.setPadding(dp(13),dp(8),dp(13),dp(8));
        search.setBackground(borderedRound(CARD,BORDER,13));
        LinearLayout.LayoutParams sp=params(-1,dp(48));sp.bottomMargin=dp(9);
        stationContainer.addView(search,sp);

        TextView playAll=actionButton("▶  TOUT LIRE",true);
        playAll.setTextSize(13);
        LinearLayout.LayoutParams pp=params(-1,dp(44));pp.bottomMargin=dp(8);
        stationContainer.addView(playAll,pp);
        musicResultsContainer = new LinearLayout(this);
        musicResultsContainer.setOrientation(LinearLayout.VERTICAL);
        stationContainer.addView(musicResultsContainer,params(-1,-2));
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                currentMusicQuery=s.toString().trim();
                musicVisibleLimit=100;
                renderMusicSearchResults();
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });
        renderMusicSearchResults();
        playAll.setOnClickListener(v -> {
            List<MusicTrack> matching=getMatchingMusicTracks();
            if(!matching.isEmpty()) playMusicQueue(matching,0);
        });
    }

    private List<MusicTrack> getMatchingMusicTracks() {
        List<MusicTrack> matches=new ArrayList<>();
        String q=currentMusicQuery.toLowerCase(java.util.Locale.ROOT);
        for(MusicTrack t:currentMusicTracks) {
            String hay=(t.title+" "+t.artist+" "+t.album).toLowerCase(java.util.Locale.ROOT);
            if(q.isEmpty()||hay.contains(q)) matches.add(t);
        }
        return matches;
    }

    private void renderMusicSearchResults() {
        if(musicResultsContainer==null)return;
        musicResultsContainer.removeAllViews();
        List<MusicTrack> matches=getMatchingMusicTracks();
        stationCount.setText(matches.size()+" / "+currentMusicTracks.size()+" MORCEAUX");
        if(matches.isEmpty()) {
            musicResultsContainer.addView(text("Aucun résultat pour cette recherche.",13,MUTED,false));
            return;
        }
        int count=Math.min(musicVisibleLimit,matches.size());
        for(int i=0;i<count;i++) {
            final int index=i;
            MusicTrack track=matches.get(i);
            LinearLayout card=new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(10),dp(8),dp(10),dp(8));
            card.setBackground(borderedRound(CARD,BORDER,13));
            LinearLayout.LayoutParams cp=params(-1,dp(68));cp.bottomMargin=dp(6);
            musicResultsContainer.addView(card,cp);
            TextView musicIcon=text("♫",21,GREEN,true);
            musicIcon.setGravity(Gravity.CENTER);
            musicIcon.setBackground(round(CARD2,11));
            card.addView(musicIcon,params(dp(46),dp(46)));
            LinearLayout info=new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setGravity(Gravity.CENTER_VERTICAL);
            info.setPadding(dp(11),0,dp(4),0);
            card.addView(info,new LinearLayout.LayoutParams(0,-1,1));
            TextView songTitle=text(track.title,13,WHITE,true);
            songTitle.setMaxLines(2);
            songTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
            info.addView(songTitle);
            TextView artist=text(track.artist,9,MUTED,false);
            LinearLayout.LayoutParams ap=params(-1,-2);ap.topMargin=dp(3);
            info.addView(artist,ap);
            TextView play=text("▶",14,GREEN,true);
            play.setGravity(Gravity.CENTER);
            card.addView(play,params(dp(34),dp(44)));
            card.setOnClickListener(v -> playMusicQueue(matches,index));
        }
        if(count<matches.size()) {
            TextView more=actionButton("AFFICHER 100 DE PLUS  ("+(matches.size()-count)+")",false);
            LinearLayout.LayoutParams mp=params(-1,dp(44));mp.topMargin=dp(5);
            musicResultsContainer.addView(more,mp);
            more.setOnClickListener(v->{musicVisibleLimit+=100;renderMusicSearchResults();});
        }
    }
    private void playMusicQueue(List<MusicTrack> tracks,int start) {
        if(controller==null||tracks.isEmpty())return;
        List<MediaItem> items=new ArrayList<>();
        for(MusicTrack t:tracks) {
            MediaMetadata md=new MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).setAlbumTitle(t.album).build();
            items.add(new MediaItem.Builder().setUri(t.uri).setMediaMetadata(md).build());
        }
        MusicTrack current=tracks.get(start);nowPlaying.setText(current.title);playbackStatus.setText("MUSIQUE LOCALE • "+current.artist);
        controller.setMediaItems(items,start,0L);controller.prepare();controller.play();
    }

    private void playMusicTrack(MusicTrack track) { playMusicQueue(java.util.Collections.singletonList(track),0); }

    private void showAddDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(8), dp(4), dp(8), 0);
        EditText name = new EditText(this); name.setSingleLine(true); name.setHint("Nom de la radio");
        form.addView(name);
        EditText url = new EditText(this); url.setSingleLine(true);
        url.setHint("URL du flux audio (https://...)");
        url.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(url);
        new AlertDialog.Builder(this).setTitle("Ajouter une radio").setView(form)
            .setNegativeButton("Annuler", null).setPositiveButton("Enregistrer", (d, w) -> {
                String n = name.getText().toString().trim();
                String u = url.getText().toString().trim();
                if (n.isEmpty() || !(u.startsWith("https://") || u.startsWith("http://"))) {
                    Toast.makeText(this, "Entre un nom et une URL valide", Toast.LENGTH_LONG).show(); return;
                }
                stations.add(new RadioStation(n, u)); saveStations(); renderStations();
            }).show();
    }

    private void showM3uPage() {
        stationContainer.removeAllViews();
        pageTitle.setText("Mes listes M3U");
        pageAction.setVisibility(android.view.View.VISIBLE);
        pageAction.setText("+");
        pageAction.setOnClickListener(v -> showM3uDialog());
        stationCount.setVisibility(android.view.View.VISIBLE);
        currentM3uChannels=new ArrayList<>();
        for(RadioStation st:stations) if(!"RADIO".equals(st.group)) currentM3uChannels.add(st);
        currentM3uQuery="";
        m3uVisibleLimit=100;
        EditText search=new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(WHITE);
        search.setHintTextColor(MUTED);
        search.setHint("Rechercher une chaîne…");
        search.setPadding(dp(13),dp(8),dp(13),dp(8));
        search.setBackground(borderedRound(CARD,BORDER,13));
        LinearLayout.LayoutParams sp=params(-1,dp(48));sp.bottomMargin=dp(9);
        stationContainer.addView(search,sp);
        m3uResultsContainer=new LinearLayout(this);
        m3uResultsContainer.setOrientation(LinearLayout.VERTICAL);
        stationContainer.addView(m3uResultsContainer,params(-1,-2));
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            @Override public void onTextChanged(CharSequence s,int start,int before,int count) {
                currentM3uQuery=s.toString().trim();
                m3uVisibleLimit=100;
                renderM3uResults();
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });
        renderM3uResults();
    }

    private void renderM3uResults() {
        if(m3uResultsContainer==null)return;
        m3uResultsContainer.removeAllViews();
        String q=currentM3uQuery.toLowerCase(java.util.Locale.ROOT);
        List<RadioStation> matches=new ArrayList<>();
        for(RadioStation st:currentM3uChannels) {
            if(q.isEmpty()||(st.name+" "+st.group).toLowerCase(java.util.Locale.ROOT).contains(q)) matches.add(st);
        }
        stationCount.setText(matches.size()+" / "+currentM3uChannels.size()+" CHAÎNES");
        if(matches.isEmpty()) {
            m3uResultsContainer.addView(text(currentM3uChannels.isEmpty()?"Aucune chaîne importée. Appuie sur + pour importer un fichier M3U.":"Aucun résultat pour cette recherche.",13,MUTED,false));
            return;
        }
        int count=Math.min(m3uVisibleLimit,matches.size());
        for(int i=0;i<count;i++) {
            RadioStation channel=matches.get(i);
            LinearLayout card=new LinearLayout(this);card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(14),dp(10),dp(12),dp(10));card.setBackground(borderedRound(CARD,BORDER,15));
            LinearLayout.LayoutParams cp=params(-1,dp(62));cp.bottomMargin=dp(7);m3uResultsContainer.addView(card,cp);
            TextView icon=text("≋",24,GREEN,true);card.addView(icon,params(dp(42),-2));
            LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);info.setGravity(Gravity.CENTER_VERTICAL);
            info.setPadding(dp(10),0,0,0);card.addView(info,new LinearLayout.LayoutParams(0,-1,1));
            info.addView(text(channel.name,13,WHITE,true));
            info.addView(text(channel.group,9,MUTED,false));
            TextView play=text("▶",14,GREEN,true);card.addView(play,params(dp(28),dp(42)));
            card.setOnClickListener(v -> playSingleStation(channel));
        }
        if(count<matches.size()) {
            TextView more=actionButton("AFFICHER 100 DE PLUS  ("+(matches.size()-count)+")",false);
            LinearLayout.LayoutParams mp=params(-1,dp(44));mp.topMargin=dp(5);
            m3uResultsContainer.addView(more,mp);
            more.setOnClickListener(v->{m3uVisibleLimit+=100;renderM3uResults();});
        }
    }

    private void showM3uDialog() {
        EditText link = new EditText(this);
        link.setSingleLine(true);
        link.setHint("Colle le lien direct du fichier .m3u");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        new AlertDialog.Builder(this).setTitle("Importer une liste M3U")
            .setMessage("Ajoute une liste de radios au format M3U, ou importe un fichier depuis le téléphone.")
            .setView(link)
            .setNeutralButton("Choisir un fichier", (d, w) -> {
                android.content.Intent pick = new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(android.content.Intent.CATEGORY_OPENABLE);
                pick.setType("*/*");
                startActivityForResult(pick, PICK_M3U_FILE);
            })
            .setNegativeButton("Annuler", null)
            .setPositiveButton("Importer le lien", (d, w) -> {
                String value = link.getText().toString().trim();
                if (!(value.startsWith("https://") || value.startsWith("http://"))) {
                    Toast.makeText(this, "Entre un lien HTTP/HTTPS valide", Toast.LENGTH_LONG).show();
                    return;
                }
                importM3uFromUrl(value);
            }).show();
    }

    private void importM3uFromUrl(String address) {
        Toast.makeText(this, "Chargement de la liste M3U…", Toast.LENGTH_SHORT).show();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        executor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(address).openConnection();
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(20000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent", "SawSietRadio/1.5");
                try (InputStream input = connection.getInputStream()) {
                    List<RadioStation> imported = parseM3u(input, address);
                    runOnUiThread(() -> finishM3uImport(imported));
                }
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Impossible de lire la liste M3U : " + e.getMessage(), Toast.LENGTH_LONG).show());
            } finally {
                if (connection != null) connection.disconnect();
                executor.shutdown();
            }
        });
    }

    private List<RadioStation> parseM3u(InputStream input, String baseAddress) throws Exception {
        List<RadioStation> result = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(input, java.nio.charset.StandardCharsets.UTF_8), 65536);
        String item;
        String pendingName = null;
        String pendingGroup = "Autres";
        while ((item = reader.readLine()) != null) {
            item=item.trim();
            if(item.isEmpty()) continue;
            if(item.startsWith("#EXT-X-")) {
                result.clear();
                result.add(new RadioStation("Flux M3U8",baseAddress,"M3U8"));
                return result;
            }
            if(item.startsWith("#EXTINF:")) {
                int comma=item.indexOf(',');
                pendingName=comma>=0&&comma+1<item.length()?item.substring(comma+1).trim():"Chaîne M3U";
                int groupAt=item.indexOf("group-title=");
                if(groupAt>=0) { int q1=item.indexOf('"',groupAt);int q2=q1>=0?item.indexOf('"',q1+1):-1;pendingGroup=q1>=0&&q2>q1?item.substring(q1+1,q2):"Autres"; }
                else pendingGroup="Autres";
            } else if(item.startsWith("#EXTGRP:")) {
                pendingGroup=item.substring(8).trim();
            } else if(!item.startsWith("#")) {
                String stream=item;
                try { stream=new URL(new URL(baseAddress),item).toString(); } catch(Exception ignored) {}
                String name=pendingName==null||pendingName.isEmpty()?"Radio M3U "+(result.size()+1):pendingName;
                result.add(new RadioStation(name,stream,pendingGroup));
                pendingName=null;pendingGroup="Autres";
            }
        }
        if(result.isEmpty()&&baseAddress.toLowerCase(java.util.Locale.ROOT).contains(".m3u8"))
            result.add(new RadioStation("Flux M3U8",baseAddress));
        return result;
    }

    private void finishM3uImport(List<RadioStation> imported) {
        if (imported == null || imported.isEmpty()) {
            Toast.makeText(this, "Aucune station trouvée. Vérifie le lien ou le format M3U.", Toast.LENGTH_LONG).show();
            return;
        }
        stations.addAll(imported);
        saveStations();
        showM3uPage();
        Toast.makeText(this, imported.size() + " chaîne(s) M3U ajoutée(s)", Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_M3U_FILE && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            ExecutorService executor = Executors.newSingleThreadExecutor();
            executor.execute(() -> {
                try (InputStream input = getContentResolver().openInputStream(uri)) {
                    if (input == null) throw new Exception("Fichier inaccessible");
                    List<RadioStation> imported = parseM3u(input, "");
                    runOnUiThread(() -> finishM3uImport(imported));
                } catch (Exception e) {
                    runOnUiThread(() -> Toast.makeText(this, "Erreur de lecture du fichier : " + e.getMessage(), Toast.LENGTH_LONG).show());
                } finally { executor.shutdown(); }
            });
        }
    }

    private void showYouTubeDialog() {
        EditText link = new EditText(this);
        link.setSingleLine(true);
        link.setHint("Colle le lien YouTube");
        link.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        new AlertDialog.Builder(this).setTitle("Lire une vidéo YouTube")
            .setMessage("La vidéo sera affichée dans l'application. Certaines vidéos interdisent la lecture intégrée.")
            .setView(link).setNegativeButton("Annuler", null)
            .setPositiveButton("Lire", (d, w) -> {
                String value = link.getText().toString().trim();
                String videoId = extractYouTubeId(value);
                if (videoId == null) {
                    Toast.makeText(this, "Lien YouTube invalide", Toast.LENGTH_LONG).show();
                    return;
                }
                android.content.Intent intent = new android.content.Intent(this, YouTubeActivity.class);
                intent.putExtra("video_id", videoId);
                startActivity(intent);
            }).show();
    }

    private String extractYouTubeId(String value) {
        try {
            Uri uri = Uri.parse(value);
            String host = uri.getHost();
            if (host == null) return null;
            String id = null;
            if (host.equals("youtu.be") || host.endsWith(".youtu.be")) {
                id = uri.getLastPathSegment();
            } else if (host.equals("youtube.com") || host.endsWith(".youtube.com")
                    || host.equals("m.youtube.com")) {
                id = uri.getQueryParameter("v");
                if (id == null) {
                    List<String> parts = uri.getPathSegments();
                    if (parts.size() >= 2 && (parts.get(0).equals("shorts")
                            || parts.get(0).equals("embed") || parts.get(0).equals("live"))) {
                        id = parts.get(1);
                    }
                }
            }
            if (id != null && id.matches("[A-Za-z0-9_-]{11}")) return id;
        } catch (Exception ignored) {}
        return null;
    }

    private void loadStations() {
        for (String[] s : DEFAULT_STATIONS) stations.add(new RadioStation(s[0], s[1]));
        try {
            JSONArray a = new JSONArray(preferences.getString("custom_radios", "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                stations.add(new RadioStation(o.getString("name"), o.getString("url"), o.optString("group","RADIO")));
            }
        } catch (Exception ignored) {}
    }
    private void saveStations() {
        JSONArray a = new JSONArray();
        for (int i = DEFAULT_STATIONS.length; i < stations.size(); i++) {
            try {
                JSONObject o = new JSONObject(); o.put("name", stations.get(i).name);
                o.put("url", stations.get(i).url); o.put("group",stations.get(i).group); a.put(o);
            } catch (Exception ignored) {}
        }
        preferences.edit().putString("custom_radios", a.toString()).apply();
    }
    private void loadFavorites() {
        String saved = preferences.getString("favorites", "");
        if (!saved.isEmpty()) for (String u : saved.split("\n")) if (!u.isEmpty()) favorites.add(u);
    }
    private void saveFavorites() {
        StringBuilder b = new StringBuilder();
        for (String u : favorites) b.append(u).append("\n");
        preferences.edit().putString("favorites", b.toString()).apply();
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private LinearLayout.LayoutParams params(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private GradientDrawable borderedRound(int color, int stroke, int radius) {
        GradientDrawable d = round(color, radius);
        d.setStroke(dp(1), stroke);
        return d;
    }
    private GradientDrawable gradient(int[] colors, int radius) {
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, colors);
        d.setCornerRadius(dp(radius)); return d;
    }
    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }

    @Override protected void onDestroy() {
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        controller = null; super.onDestroy();
    }
}
