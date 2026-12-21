package com.example.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import java.util.Locale

object LocaleHelper {
    fun wrapContext(base: Context, languageCode: String): Context {
        val locale = if (languageCode == "am") Locale("am") else Locale.ENGLISH
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val localizedResourcesContext = base.createConfigurationContext(config)
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localizedResourcesContext.resources
            override fun getAssets(): AssetManager = localizedResourcesContext.assets
        }
    }
}
