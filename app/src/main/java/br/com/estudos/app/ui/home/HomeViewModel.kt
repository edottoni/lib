package br.com.estudos.app.ui.home

import android.app.Application
import android.net.Uri
import androidx.lifecycle.viewModelScope
import br.com.estudos.app.data.CourseEntity
import br.com.estudos.app.data.CoverChange
import br.com.estudos.app.data.StudyRepository
import br.com.estudos.app.data.plural
import br.com.estudos.app.domain.transfer.ImportPlan
import br.com.estudos.app.domain.transfer.ZipImportPlanner
import br.com.estudos.app.transfer.ZipExporter
import br.com.estudos.app.ui.BaseViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipFile

data class PendingCourseDelete(val id: String, val name: String, val message: String)

/** ZIP já lido e analisado, aguardando a confirmação do usuário. */
class PendingZipImport(val file: File, val zip: ZipFile, val plan: ImportPlan)

class HomeViewModel(
    private val app: Application,
    private val repo: StudyRepository
) : BaseViewModel() {

    /** null enquanto carrega. */
    val courses: StateFlow<List<CourseEntity>?> = repo.observeCourses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _pendingDelete = MutableStateFlow<PendingCourseDelete?>(null)
    val pendingDelete: StateFlow<PendingCourseDelete?> = _pendingDelete

    /** Texto do que está em andamento ("Exportando…"), ou null. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy

    private val _zipPreview = MutableStateFlow<PendingZipImport?>(null)
    val zipPreview: StateFlow<PendingZipImport?> = _zipPreview

    private var exportIds: List<String> = emptyList()

    fun createCourse(name: String, change: CoverChange) = launchSafely("Não foi possível criar o curso.") {
        repo.createCourse(name, (change as? CoverChange.Replace)?.file)
    }

    fun updateCourse(id: String, name: String, change: CoverChange) =
        launchSafely("Não foi possível salvar o curso.") { repo.updateCourse(id, name, change) }

    fun move(id: String, delta: Int) = launchSafely("Não foi possível reordenar.") { repo.moveCourse(id, delta) }

    fun requestDelete(course: CourseEntity) = launchSafely("Não foi possível preparar a exclusão.") {
        val summary = repo.courseDeletionSummary(course.id)
        _pendingDelete.value = PendingCourseDelete(course.id, course.name, summary.message(course.name))
    }

    fun cancelDelete() {
        _pendingDelete.value = null
    }

    fun confirmDelete() {
        val pending = _pendingDelete.value ?: return
        _pendingDelete.value = null
        launchSafely("Não foi possível excluir o curso.") {
            repo.deleteCourse(pending.id)
            toast("Curso excluído.")
        }
    }

    // ---------------------------------------------------------------- exportar
    fun setExportSelection(ids: List<String>) {
        exportIds = ids
    }

    fun export(uri: Uri) {
        val ids = exportIds
        if (ids.isEmpty()) {
            toast("Nenhum curso selecionado para exportar.")
            return
        }
        viewModelScope.launch {
            _busy.value = "Exportando… (vídeos grandes podem demorar)"
            try {
                val tree = repo.loadExportTree(ids)
                val stats = withContext(Dispatchers.IO) {
                    val out = app.contentResolver.openOutputStream(uri, "w")
                        ?: throw IOException("Não foi possível gravar no local escolhido.")
                    out.use { ZipExporter.export(app, it, tree) }
                }
                var message = "Exportado: ${plural(stats.courses, "curso", "cursos")}, " +
                    "${plural(stats.exercises, "exercício", "exercícios")}, " +
                    "${plural(stats.questions, "questão", "questões")}, " +
                    plural(stats.media, "mídia", "mídias") + "."
                if (stats.signs > 0) {
                    message += " Sinais: ${stats.signs} (${plural(stats.signMedia, "mídia", "mídias")})."
                }
                if (stats.grammarFolders > 0) {
                    message += " Gramática: ${plural(stats.grammarSets, "exercício-base", "exercícios-base")}, " +
                        "${plural(stats.grammarQuestions, "questão", "questões")}."
                }
                if (stats.missingMedia > 0) {
                    message += " Atenção: ${plural(stats.missingMedia, "arquivo de mídia não foi encontrado", "arquivos de mídia não foram encontrados")}."
                }
                toast(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("A exportação falhou. Verifique o espaço livre e tente de novo.")
            } finally {
                _busy.value = null
            }
        }
    }

    // ---------------------------------------------------------------- importar
    fun onZipPicked(uri: Uri) {
        viewModelScope.launch {
            _busy.value = "Lendo o ZIP…"
            var temp: File? = null
            var zip: ZipFile? = null
            try {
                val result = withContext(Dispatchers.IO) {
                    val file = File(app.cacheDir, "import_" + UUID.randomUUID().toString() + ".zip")
                    temp = file
                    val input = app.contentResolver.openInputStream(uri)
                        ?: throw IOException("Não foi possível abrir o arquivo.")
                    input.use { source -> file.outputStream().use { sink -> source.copyTo(sink, 64 * 1024) } }
                    val opened = ZipFile(file)
                    zip = opened
                    PendingZipImport(file, opened, ZipImportPlanner.plan(opened))
                }
                discardZip()
                _zipPreview.value = result
            } catch (e: CancellationException) {
                zip?.close()
                temp?.delete()
                throw e
            } catch (e: ZipException) {
                zip?.close()
                temp?.delete()
                toast("O arquivo escolhido não é um ZIP válido.")
            } catch (e: Exception) {
                zip?.close()
                temp?.delete()
                toast("Não foi possível ler o arquivo ZIP.")
            } finally {
                _busy.value = null
            }
        }
    }

    fun cancelZipImport() {
        discardZip()
    }

    fun confirmZipImport(replaceSameName: Boolean = false) {
        val pending = _zipPreview.value ?: return
        if (!pending.plan.canImport) return
        _zipPreview.value = null
        viewModelScope.launch {
            _busy.value = "Importando… (vídeos grandes podem demorar)"
            try {
                val extra = repo.importPlan(pending.plan, pending.zip, replaceSameName)
                val s = pending.plan.stats
                var message = "Importado: ${plural(s.courses, "curso", "cursos")}, " +
                    "${plural(s.exercises, "exercício", "exercícios")}, " +
                    "${plural(s.questions, "questão", "questões")}, " +
                    plural(s.media, "mídia", "mídias") + "."
                if (extra.signs > 0) message += " Sinais: ${extra.signs} (${plural(extra.signMedia, "mídia", "mídias")})."
                if (extra.grammarSets > 0) {
                    message += " Gramática: ${plural(extra.grammarSets, "exercício-base", "exercícios-base")}, " +
                        "${plural(extra.grammarQuestions, "questão", "questões")}."
                }
                if (extra.warnings.isNotEmpty()) message += " Avisos: ${extra.warnings.size} (veja a pré-visualização de novo se precisar)."
                toast(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("A importação falhou e nada foi alterado. Verifique o espaço livre.")
            } finally {
                closeQuietly(pending)
                _busy.value = null
            }
        }
    }

    private fun discardZip() {
        val old = _zipPreview.value
        _zipPreview.value = null
        if (old != null) closeQuietly(old)
    }

    private fun closeQuietly(p: PendingZipImport) {
        try {
            p.zip.close()
        } catch (e: Exception) {
            // Ignorado.
        }
        p.file.delete()
    }

    override fun onCleared() {
        val old = _zipPreview.value
        if (old != null) closeQuietly(old)
        super.onCleared()
    }
}
