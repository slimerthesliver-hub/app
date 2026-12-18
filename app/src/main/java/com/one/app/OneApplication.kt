package com.one.app

import android.app.Application
import com.one.app.di.AppContainer
import com.one.app.di.DefaultAppContainer

/**
 * Ponto de inicialização da aplicação mantendo o container de dependências,
 * recuperando eventuais sessões interrompidas e agendando sincronização quando autenticado.
 */
class OneApplication : Application() {
    val appContainer: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        appContainer.activityWorkScheduler.scheduleInterruptedRecovery()
        if (appContainer.authRepository.currentSession.value != null) {
            appContainer.activityWorkScheduler.scheduleSync(forceRetryFailed = false)
        }
    }
}
