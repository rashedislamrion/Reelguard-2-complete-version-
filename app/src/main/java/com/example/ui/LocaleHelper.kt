package com.example.ui

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import com.example.domain.AppLanguage
import java.util.Locale

object LocaleHelper {

    fun resolveLocale(language: AppLanguage): Locale {
        return when (language) {
            AppLanguage.BENGALI -> Locale.Builder().setLanguage("bn").build()
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.AUTO -> Locale.getDefault()
        }
    }

    /**
     * Wraps [base] in a [ContextWrapper] that overrides only [resources] and [assets] for [language]
     * while preserving [base] in the ContextWrapper chain (so Activity, ActivityResultRegistryOwner,
     * OnBackPressedDispatcherOwner, and Window lookups continue to succeed).
     */
    fun localizedContext(base: Context, language: AppLanguage): Context {
        val locale = resolveLocale(language)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        val configContext = base.createConfigurationContext(config)
        return LocalizedContextWrapper(base, configContext.resources)
    }

    private class LocalizedContextWrapper(
        base: Context,
        private val localizedResources: Resources,
    ) : ContextWrapper(base) {
        override fun getResources(): Resources = localizedResources
        override fun getAssets(): AssetManager = localizedResources.assets
    }
}
