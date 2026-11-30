package app.focuser.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.focuser.AppContainer
import app.focuser.FocuserApp

/** Returns the [AppContainer] of the running application. */
@Composable
fun rememberAppContainer(): AppContainer =
    (LocalContext.current.applicationContext as FocuserApp).container

/** Creates a screen ViewModel from the container (manual DI, doc-2 §9). */
@Composable
inline fun <reified VM : ViewModel> containerViewModel(
    crossinline create: (AppContainer) -> VM,
): VM {
    val container = rememberAppContainer()
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}
