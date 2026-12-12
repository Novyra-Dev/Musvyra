package dev.stash.app.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dev.stash.app.data.ocr.MlKitOcrEngine
import dev.stash.app.data.ocr.OcrEngine
import dev.stash.app.data.secret.KeystoreKey
import dev.stash.app.data.secret.SecretVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton @ApplicationScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Keystore key is fetched lazily on first use, so it costs nothing at startup. */
    @Provides @Singleton
    fun secretVault(): SecretVault = SecretVault(KeystoreKey::get)

    /** Swap this binding to change OCR backend (e.g. Tesseract for an F-Droid build). */
    @Provides @Singleton
    fun ocr(): OcrEngine = MlKitOcrEngine()
}
