package app.kurozora.ui.screens.welcome

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kurozora.ui.components.ErrorMessageProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kurozorakit.core.KurozoraKit
import kurozorakit.shared.Result

data class WelcomeState(
    val pageSlug: String = "welcome",
    val expandedFaqIndex: Int? = 0,
    val contactSubject: String = "",
    val contactBody: String = "",
    val legalContent: String? = null,
    val isLegalLoading: Boolean = false,
    val legalError: String? = null,
    val apiVersion: String? = null,
)

/**
 * `WelcomeViewModel` wired directly to `kurozorakit-android` (`legal().getPrivacyPolicy`,
 * `legal().getTermsOfUse`, `misc().getAppInfo`).
 */
class WelcomeViewModel(
    private val kurozoraKit: KurozoraKit = KurozoraKit.mock { latencyMs = 0L },
) : ViewModel() {
    private val _state = MutableStateFlow(WelcomeState())
    val state: StateFlow<WelcomeState> = _state.asStateFlow()

    private var lastLoadedLegalSlug: String? = null

    fun setPageSlug(slug: String, forceRefresh: Boolean = false) {
        val isLegalSlug = slug == "privacy-policy" || slug == "terms-of-use"
        val current = _state.value
        if (!forceRefresh && current.pageSlug == slug) {
            if (!isLegalSlug || (lastLoadedLegalSlug == slug && !current.legalContent.isNullOrBlank() && !current.isLegalLoading)) {
                return
            }
        }
        _state.update {
            it.copy(
                pageSlug = slug,
                expandedFaqIndex = if (it.pageSlug != slug) 0 else it.expandedFaqIndex,
                legalContent = if (isLegalSlug && it.pageSlug != slug) null else it.legalContent,
                legalError = if (isLegalSlug) null else it.legalError,
            )
        }
        if (isLegalSlug) {
            fetchLegalDocument(slug, forceRefresh = forceRefresh)
        }
    }

    fun retryLegalDocument() {
        val slug = _state.value.pageSlug
        if (slug == "privacy-policy" || slug == "terms-of-use") {
            fetchLegalDocument(slug, forceRefresh = true)
        }
    }

    fun fetchLegalDocument(slug: String, forceRefresh: Boolean = false) {
        val current = _state.value
        if (!forceRefresh && lastLoadedLegalSlug == slug && !current.legalContent.isNullOrBlank() && !current.isLegalLoading) {
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isLegalLoading = true, legalError = null) }
            val res = if (slug == "terms-of-use") {
                kurozoraKit.legal().getTermsOfUse()
            } else {
                kurozoraKit.legal().getPrivacyPolicy()
            }
            when (res) {
                is Result.Success -> {
                    lastLoadedLegalSlug = slug
                    _state.update {
                        it.copy(
                            legalContent = res.data.data.attributes.text,
                            isLegalLoading = false,
                            legalError = null,
                        )
                    }
                }
                is Result.Error -> {
                    _state.update {
                        it.copy(
                            isLegalLoading = false,
                            legalError = ErrorMessageProvider.getMessage(res.error),
                        )
                    }
                }
            }
            val infoRes = kurozoraKit.misc().getAppInfo()
            if (infoRes is Result.Success) {
                _state.update { it.copy(apiVersion = infoRes.data.meta.version) }
            }
        }
    }

    fun toggleFaq(index: Int) {
        _state.update {
            it.copy(expandedFaqIndex = if (it.expandedFaqIndex == index) null else index)
        }
    }

    fun updateContactSubject(subject: String) {
        _state.update { it.copy(contactSubject = subject) }
    }

    fun updateContactBody(body: String) {
        _state.update { it.copy(contactBody = body) }
    }
}
