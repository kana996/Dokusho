package com.moyue.reader

import android.app.Application
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader

class MoyueApp : Application() {
    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
    }
}
