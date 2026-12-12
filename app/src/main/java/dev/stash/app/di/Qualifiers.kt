package dev.stash.app.di

import javax.inject.Qualifier

/** Process-wide scope for work that must outlive a single screen (e.g. OCR after the share sheet closes). */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class ApplicationScope
