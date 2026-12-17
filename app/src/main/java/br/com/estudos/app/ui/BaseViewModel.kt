package br.com.estudos.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/** Fábrica simples: cria o ViewModel com os argumentos já capturados. */
class VmFactory<T : ViewModel>(private val producer: () -> T) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <V : ViewModel> create(modelClass: Class<V>): V = producer() as V
}

abstract class BaseViewModel : ViewModel() {
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)

    /** Mensagens de sucesso/erro para o Snackbar. */
    val messages: SharedFlow<String> = _messages

    protected fun toast(message: String) {
        _messages.tryEmit(message)
    }

    /** Executa a operação sem nunca derrubar o app: falhas viram mensagem em português. */
    protected fun launchSafely(errorMessage: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast(errorMessage)
            }
        }
    }
}
