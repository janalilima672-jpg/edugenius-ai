package com.edugenius.ai;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.JavascriptInterface;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import androidx.webkit.WebViewAssetLoader;
import java.util.Locale;

public class MainActivity extends Activity {
    private WebView webView;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private String pendingText;
    private String pendingLanguage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/", new WebViewAssetLoader.AssetsPathHandler(this))
            .build();

        webView = new WebView(this);
        webView.getSettings().setJavaScriptEnabled(true);
        webView.getSettings().setMediaPlaybackRequiresUserGesture(false);
        webView.getSettings().setDomStorageEnabled(true);

        webView.addJavascriptInterface(new Object() {
            @JavascriptInterface
            public void speak(String text, String language) {
                runOnUiThread(() -> speakText(text, language));
            }

            @JavascriptInterface
            public void stop() {
                runOnUiThread(() -> {
                    if (tts != null) tts.stop();
                });
            }
        }, "AndroidTTS");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public android.webkit.WebResourceResponse shouldInterceptRequest(
                WebView view, android.webkit.WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }
        });

        tts = new TextToSpeech(this, status -> {
            ttsReady = (status == TextToSpeech.SUCCESS);
            if (ttsReady && pendingText != null) {
                speakText(pendingText, pendingLanguage);
                pendingText = null;
            }
        });


        setContentView(webView);
        webView.loadUrl("https://appassets.androidplatform.net/index.html");
    }

    private void speakText(String text, String language) {
        if (text == null || text.trim().isEmpty()) return;

        if (!ttsReady || tts == null) {
            pendingText = text;
            pendingLanguage = language;
            return;
        }

        Locale locale = Locale.forLanguageTag(
            language == null ? "en-IN" : language
        );

        int result = tts.setLanguage(locale);

        if (result == TextToSpeech.LANG_MISSING_DATA ||
            result == TextToSpeech.LANG_NOT_SUPPORTED) {
            tts.setLanguage(Locale.forLanguageTag("en-IN"));
        }

        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                runOnUiThread(() -> webView.evaluateJavascript(
                    "if(window.onNativeTtsStart) window.onNativeTtsStart();", null));
            }

            @Override
            public void onDone(String id) {
                runOnUiThread(() -> webView.evaluateJavascript(
                    "if(window.onNativeTtsDone) window.onNativeTtsDone();", null));
            }

            @Override
            public void onError(String id) {
                runOnUiThread(() -> webView.evaluateJavascript(
                    "if(window.onNativeTtsError) window.onNativeTtsError();", null));
            }
        });

        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "edugenius_voice");
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            tts.stop();
            tts.shutdown();
        }
        if (webView != null) webView.destroy();
        super.onDestroy();
    }
}
