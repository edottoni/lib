package br.com.estudos.app

import android.app.Application
import br.com.estudos.app.data.AppDatabase
import br.com.estudos.app.data.ExtrasRepository
import br.com.estudos.app.data.GrammarRepository
import br.com.estudos.app.data.SignRepository
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.ThumbCleaner
import br.com.estudos.app.data.TheoryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class StudyApp : Application() {
    lateinit var repository: StudyRepository
        private set
    lateinit var signRepository: SignRepository
        private set
    lateinit var grammarRepository: GrammarRepository
        private set
    lateinit var theoryRepository: TheoryRepository
        private set
    lateinit var extrasRepository: ExtrasRepository
        private set

    override fun onCreate() {
        super.onCreate()
        val database = AppDatabase.build(this)
        repository = StudyRepository(database, this)
        signRepository = SignRepository(database, this)
        grammarRepository = GrammarRepository(database, this)
        theoryRepository = TheoryRepository(database, this)
        extrasRepository = ExtrasRepository(database, this)
        // Limpeza segura de miniaturas sem nenhum registro (mais antigas que 1 hora).
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ThumbCleaner.collectOrphans(this@StudyApp, database)
            } catch (e: Exception) {
                // Não impede o app de abrir.
            }
        }
    }
}
