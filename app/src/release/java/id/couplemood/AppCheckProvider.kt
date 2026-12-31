package id.couplemood

import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

internal object AppCheckProvider {
    fun factory() = PlayIntegrityAppCheckProviderFactory.getInstance()
}
