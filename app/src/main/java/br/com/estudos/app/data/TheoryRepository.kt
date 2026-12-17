package br.com.estudos.app.data

import android.content.Context
import androidx.room.withTransaction
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.domain.video.YouTubeRef
import br.com.estudos.app.files.ThumbStore
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Apaga a miniatura do disco SÓ se nenhum registro (Teoria ou Gramática) ainda a usa. */
object ThumbCleaner {
    suspend fun deleteIfOrphan(context: Context, db: AppDatabase, name: String?) {
        if (name.isNullOrEmpty()) return
        val uses = db.theoryDao().countThumb(name) + db.grammarDao().countThumb(name)
        if (uses == 0) ThumbStore.delete(context, name)
    }

    /** Limpeza na abertura do app: miniaturas sem nenhum registro e com mais de 1 hora. */
    suspend fun collectOrphans(context: Context, db: AppDatabase) {
        val used = (db.theoryDao().allThumbFiles() + db.grammarDao().allThumbFiles()).toSet()
        val limit = System.currentTimeMillis() - 60 * 60 * 1000
        ThumbStore.dir(context).listFiles()?.forEach { f ->
            if (f.isFile && f.name !in used && f.lastModified() < limit) f.delete()
        }
    }
}

/** Blocos da área Teoria: textos formatados e vídeos do YouTube (cartões com miniatura e título guardados offline). */
class TheoryRepository(private val db: AppDatabase, private val appContext: Context) {
    private val theory = db.theoryDao()

    fun observeBlocks(folderId: String?): Flow<List<TheoryBlockEntity>> = theory.observe(FixedAreas.THEORY_COURSE, folderId)
    fun observeFavorites(): Flow<List<TheoryBlockEntity>> = theory.observeFavorites()
    suspend fun getBlock(id: String): TheoryBlockEntity? = theory.getById(id)

    /** Cria ou atualiza um bloco de texto formatado. Devolve o ID. */
    suspend fun saveText(folderId: String?, id: String?, title: String, code: String): String {
        val now = System.currentTimeMillis()
        if (id == null) {
            val newId = UUID.randomUUID().toString()
            theory.insert(
                TheoryBlockEntity(
                    newId, FixedAreas.THEORY_COURSE, folderId, "TEXT", title.trim(), code, "", "", "", false, false,
                    theory.maxPosition(FixedAreas.THEORY_COURSE, folderId) + 1, now, now
                )
            )
            return newId
        }
        val existing = theory.getById(id) ?: throw IllegalStateException("Bloco não encontrado.")
        theory.update(existing.copy(title = title.trim(), content = code, updatedAt = now))
        return id
    }

    suspend fun addVideo(folderId: String?, ref: YouTubeRef, title: String, titleManual: Boolean, thumbFile: String?): String {
        val now = System.currentTimeMillis()
        val id = UUID.randomUUID().toString()
        theory.insert(
            TheoryBlockEntity(
                id, FixedAreas.THEORY_COURSE, folderId, "VIDEO", title.trim(), "", ref.canonicalUrl, ref.id, thumbFile.orEmpty(),
                titleManual, false, theory.maxPosition(FixedAreas.THEORY_COURSE, folderId) + 1, now, now
            )
        )
        return id
    }

    /** Atualiza título e/ou miniatura. `thumbFile == null` mantém a atual; a antiga só é apagada se ninguém mais a usa. */
    suspend fun updateVideo(id: String, title: String, titleManual: Boolean, thumbFile: String?) {
        val existing = theory.getById(id) ?: return
        val oldThumb = existing.thumbFile
        theory.update(
            existing.copy(
                title = title.trim(), titleManual = titleManual,
                thumbFile = thumbFile ?: existing.thumbFile, updatedAt = System.currentTimeMillis()
            )
        )
        if (thumbFile != null && thumbFile != oldThumb) ThumbCleaner.deleteIfOrphan(appContext, db, oldThumb)
    }

    suspend fun delete(id: String) {
        val existing = theory.getById(id) ?: return
        theory.delete(id)
        ThumbCleaner.deleteIfOrphan(appContext, db, existing.thumbFile)
    }

    suspend fun move(folderId: String?, id: String, delta: Int) {
        db.withTransaction {
            val list = theory.get(FixedAreas.THEORY_COURSE, folderId).toMutableList()
            val index = list.indexOfFirst { it.id == id }
            val other = index + delta
            if (index >= 0 && other in list.indices) {
                java.util.Collections.swap(list, index, other)
                list.forEachIndexed { i, b -> theory.setPosition(b.id, i) }
            }
        }
    }

    suspend fun setFavorite(id: String, favorite: Boolean) = theory.setFavorite(id, favorite)
}
