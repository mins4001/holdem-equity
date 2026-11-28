package com.mins.holdem;

import android.annotation.SuppressLint;
import android.content.Context;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import androidx.webkit.WebViewAssetLoader;

/** 계산기 화면(assets/index.html)을 https 주소처럼 띄워요 — 저장값·백그라운드 계산이 웹과 같게 돌아가요. */
final class Web {
    static final String URL = "https://appassets.androidplatform.net/assets/index.html";

    @SuppressLint("SetJavaScriptEnabled")
    static WebView make(Context c, boolean mini) {
        WebView w = new WebView(c);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(c)).build();
        w.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        w.setBackgroundColor(0xFF0C1A17);
        w.setVerticalScrollBarEnabled(false);
        w.loadUrl(URL + (mini ? "#mini" : ""));
        return w;
    }
}
