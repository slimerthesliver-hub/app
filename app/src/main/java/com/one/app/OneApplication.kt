package com.one.app

import android.app.Application
import com.one.app.di.AppContainer
import com.one.app.di.DefaultAppContainer

/**
 * Ponto de inicialização da aplicação mantendo o container de dependências
 * e agendando a recuperação de eventuais sessões interrompidas.
 */
class OneApplication : Application() {
    val appContainer: AppContainer by lazy {
        DefaultAppContainer(this)
    }

    override fun onCreate() {
        super.onCreate()
        appContainer.activityWorkScheduler.scheduleInterruptedRecovery()
    }
}
