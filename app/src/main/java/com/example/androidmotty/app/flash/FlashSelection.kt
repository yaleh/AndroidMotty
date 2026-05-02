package com.example.androidmotty.app.flash

sealed interface FlashProjectSelection {
    data class Remote(val projectId: String) : FlashProjectSelection

    data class Local(val packageState: LocalFlashPackageUiState) : FlashProjectSelection
}

sealed interface LocalFlashPackageUiState {
    data object Idle : LocalFlashPackageUiState

    data object Picking : LocalFlashPackageUiState

    data object Validating : LocalFlashPackageUiState

    data class Ready(val flashPackage: LocalFlashPackage) : LocalFlashPackageUiState

    data class Invalid(
        val packageName: String? = null,
        val message: String
    ) : LocalFlashPackageUiState
}
