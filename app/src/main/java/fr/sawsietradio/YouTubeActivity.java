package fr.sawsietradio;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

public class YouTubeActivity extends AppCompatActivity {
    private WebView webView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Color.BLACK);
        getWindow().setNavigationBarColor(Color.BLACK);

        String videoId = getIntent().getStringExtra("video_id");
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) {
            Toast.makeText(this, "Vidéo YouTube invalide", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(16, 8, 12, 8);
        TextView title = new TextView(this);
        title.setText("YouTube • SawSietRadio");
        title.setTextColor(Color.WHITE);
        title.setTextSize(17);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        bar.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView close = new TextView(this);
        close.setText("×");
        close.setTextColor(Color.WHITE);
        close.setTextSize(30);
        close.setGravity(Gravity.CENTER);
        close.setBackground(makeCloseBackground());
        close.setContentDescription("Fermer la vidéo");
        close.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(44, 44);
        bar.addView(close, closeParams);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        webView.setBackgroundColor(Color.BLACK);
        webView.setWebViewClient(new WebViewClient());
        webView.setWebChromeClient(new WebChromeClient());
        root.addView(webView, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);

        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width, initial-scale=1, maximum-scale=1'>"
            + "<style>html,body{margin:0;padding:0;background:#000;width:100%;height:100%;display:flex;align-items:center;justify-content:center}"
            + ".player{width:100%;aspect-ratio:16/9}iframe{width:100%;height:100%;border:0}</style></head><body>"
            + "<div class='player'><iframe src='https://www.youtube.com/embed/" + videoId
            + "?playsinline=1&autoplay=1&rel=0&enablejsapi=1&origin=https%3A%2F%2Ffr.sawsietradio' title='YouTube video player' "
            + "allow='accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share' "
            + "referrerpolicy='strict-origin-when-cross-origin' allowfullscreen></iframe></div></body></html>";
        webView.loadDataWithBaseURL("https://fr.sawsietradio/", html, "text/html", "UTF-8", null);
    }

    private android.graphics.drawable.GradientDrawable makeCloseBackground() {
        android.graphics.drawable.GradientDrawable shape = new android.graphics.drawable.GradientDrawable();
        shape.setColor(Color.rgb(36, 43, 55));
        shape.setCornerRadius(24);
        return shape;
    }

    @Override
    public void onBackPressed() {
        if (webView != null) webView.stopLoading();
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.loadUrl("about:blank");
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
