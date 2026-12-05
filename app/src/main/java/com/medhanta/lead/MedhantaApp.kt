package com.medhanta.lead

import android.app.Application
import android.webkit.CookieManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder

class MedhantaApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        CookieManager.getInstance().setAcceptCookie(true)
    }
    // Lets Coil render the Medhanta SVG logo from assets.
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { add(SvgDecoder.Factory()) }
            .build()
}
