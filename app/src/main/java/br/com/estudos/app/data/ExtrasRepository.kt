package br.com.estudos.app.data

import android.content.Context
import br.com.estudos.app.domain.extras.ReviewItem
import br.com.estudos.app.domain.extras.ReviewQueue
import br.com.estudos.app.domain.extras.SearchDoc
import br.com.estudos.app.domain.extras.SearchKind
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.domain.rich.RichCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** De qual tabela vem um favorito (necessário para removê-lo sem apagar o conteúdo). */
enum class FavoriteSource { SIGN, THEORY_BLOCK, GRAMMAR_MATERIAL }

data class FavoriteItem(val source: FavoriteSource, val doc: SearchDoc)

/**
 * Dados dos extras: fila de revisão, favoritos, índice da busca geral e histórico.
 * Tudo é lido do banco local; nada sai do aparelho.
 */
class ExtrasRepository(private val db: AppDatabase, @Suppress("unused") private val appContext: Context) {

    // ------------------------------------------------------------ revisão e sinal do dia
    suspend fun allSigns(): List<SignEntity> = db.signDao().getAllSigns()

    suspend fun reviewItems(now: Long = System.currentTimeMillis()): List<ReviewItem> {
        val dao = db.signDao()
        val mistakes = dao.signsWithRecentMistakes(now - ReviewQueue.MISTAKE_WINDOW_MS).toSet()
        return ReviewQueue.build(dao.getAllSigns(), mistakes, now)
    }

    // ------------------------------------------------------------ favoritos
    suspend fun favorites(): List<FavoriteItem> {
        val out = mutableListOf<FavoriteItem>()
        db.signDao().getAllSigns().filter { it.favorite }.forEach { s ->
            out.add(FavoriteItem(FavoriteSource.SIGN, SearchDoc(SearchKind.SIGN, s.id, s.name, s.contextText)))
        }
        db.theoryDao().observeFavorites().first().forEach { b ->
            out.add(FavoriteItem(FavoriteSource.THEORY_BLOCK, theoryDoc(b)))
        }
        val modes = mutableMapOf<String, GrammarModeEntity?>()
        db.grammarDao().getFavoriteMaterials().forEach { m ->
            val mode = modes.getOrPut(m.modeId) { db.grammarDao().getModeById(m.modeId) } ?: return@forEach
            out.add(FavoriteItem(FavoriteSource.GRAMMAR_MATERIAL, grammarDoc(m, mode)))
        }
        return out
    }

    /** Remove só a marca de favorito. O conteúdo original continua onde estava. */
    suspend fun removeFavorite(item: FavoriteItem) {
        when (item.source) {
            FavoriteSource.SIGN -> db.signDao().setFavorite(item.doc.id, false)
            FavoriteSource.THEORY_BLOCK -> db.theoryDao().setFavorite(item.doc.id, false)
            FavoriteSource.GRAMMAR_MATERIAL -> db.grammarDao().setMaterialFavorite(item.doc.id, false)
        }
    }

    // ------------------------------------------------------------ busca geral
    suspend fun searchIndex(): List<SearchDoc> {
        val docs = mutableListOf<SearchDoc>()
        val signDao = db.signDao()
        val meanings = signDao.getAllMeanings().groupBy { it.signId }
        signDao.getAllSigns().forEach { s ->
            val body = buildString {
                append(s.contextText).append(' ')
                meanings[s.id].orEmpty().forEach { m ->
                    append(m.title).append(' ').append(m.definition).append(' ')
                    append(m.examples.joinToString(" ")).append(' ')
                }
                append(s.notes)
            }
            docs.add(SearchDoc(SearchKind.SIGN, s.id, s.name, body))
        }
        db.theoryDao().getAllByCourse(FixedAreas.THEORY_COURSE).forEach { docs.add(theoryDoc(it)) }
        val modes = mutableMapOf<String, GrammarModeEntity?>()
        db.grammarDao().getAllMaterials().forEach { m ->
            val mode = modes.getOrPut(m.modeId) { db.grammarDao().getModeById(m.modeId) } ?: return@forEach
            docs.add(grammarDoc(m, mode))
        }
        db.exerciseDao().getAllByCourse(FixedAreas.THEORY_COURSE).forEach { e ->
            docs.add(
                SearchDoc(SearchKind.EXERCISE, e.id, e.name, RichCodec.parseStored(e.supportText).plainText)
            )
        }
        db.questionDao().getAll().forEach { q ->
            docs.add(
                SearchDoc(
                    SearchKind.QUESTION, q.id, q.text,
                    q.correct + " " + q.wrongAnswers.joinToString(" "), q.exerciseId
                )
            )
        }
        return docs
    }

    private fun theoryDoc(b: TheoryBlockEntity): SearchDoc =
        if (b.type == "VIDEO") {
            SearchDoc(SearchKind.VIDEO, b.id, b.title, "", b.folderId.orEmpty())
        } else {
            SearchDoc(SearchKind.THEORY, b.id, b.title, RichCodec.parseStored(b.content).plainText, b.folderId.orEmpty())
        }

    private fun grammarDoc(m: GrammarMaterialEntity, mode: GrammarModeEntity): SearchDoc {
        val ref = mode.folderId + "|" + mode.modeKey
        return if (m.type == "VIDEO") {
            SearchDoc(SearchKind.VIDEO, m.id, m.title, "", ref)
        } else {
            SearchDoc(SearchKind.GRAMMAR, m.id, m.title, RichCodec.parseStored(m.content).plainText, ref)
        }
    }

    // ------------------------------------------------------------ histórico
    fun observeSessions(limit: Int = 500): Flow<List<PracticeSessionEntity>> = db.historyDao().observeRecent(limit)

    suspend fun clearHistory() {
        db.historyDao().clear()
    }
}
