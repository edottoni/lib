package br.com.estudos.app.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses ORDER BY position ASC, createdAt ASC")
    fun observeAll(): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY position ASC, createdAt ASC")
    suspend fun getAll(): List<CourseEntity>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun getById(id: String): CourseEntity?

    @Query("SELECT * FROM courses WHERE id = :id")
    fun observeById(id: String): Flow<CourseEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM courses")
    suspend fun maxPosition(): Int

    @Insert
    suspend fun insert(course: CourseEntity)

    @Update
    suspend fun update(course: CourseEntity)

    @Query("UPDATE courses SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("DELETE FROM courses WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE courseId = :courseId AND parentId IS :parentId ORDER BY position ASC, createdAt ASC")
    fun observeChildren(courseId: String, parentId: String?): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE courseId = :courseId AND parentId IS :parentId ORDER BY position ASC, createdAt ASC")
    suspend fun getChildren(courseId: String, parentId: String?): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE courseId = :courseId ORDER BY position ASC, createdAt ASC")
    suspend fun getAllByCourse(courseId: String): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id = :id")
    fun observeById(id: String): Flow<FolderEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM folders WHERE courseId = :courseId AND parentId IS :parentId")
    suspend fun maxPosition(courseId: String, parentId: String?): Int

    @Insert
    suspend fun insert(folder: FolderEntity)

    @Update
    suspend fun update(folder: FolderEntity)

    @Query("UPDATE folders SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE folders SET parentId = :parentId, position = :position WHERE id = :id")
    suspend fun setParent(id: String, parentId: String?, position: Int)

    @Query("UPDATE folders SET signOrganization = :organization WHERE id = :id")
    suspend fun setSignOrganization(id: String, organization: String)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun delete(id: String)
}

data class ExerciseWithCount(
    @Embedded val exercise: ExerciseEntity,
    val questionCount: Int
)

@Dao
interface ExerciseDao {
    @Query(
        "SELECT e.*, (SELECT COUNT(*) FROM questions q WHERE q.exerciseId = e.id) AS questionCount " +
            "FROM exercises e WHERE e.courseId = :courseId AND e.folderId IS :folderId " +
            "ORDER BY e.position ASC, e.createdAt ASC"
    )
    fun observeWithCount(courseId: String, folderId: String?): Flow<List<ExerciseWithCount>>

    @Query("SELECT * FROM exercises WHERE courseId = :courseId AND folderId IS :folderId ORDER BY position ASC, createdAt ASC")
    suspend fun getChildren(courseId: String, folderId: String?): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE courseId = :courseId")
    suspend fun getAllByCourse(courseId: String): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getById(id: String): ExerciseEntity?

    @Query("SELECT * FROM exercises WHERE id = :id")
    fun observeById(id: String): Flow<ExerciseEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM exercises WHERE courseId = :courseId AND folderId IS :folderId")
    suspend fun maxPosition(courseId: String, folderId: String?): Int

    @Insert
    suspend fun insert(exercise: ExerciseEntity)

    @Update
    suspend fun update(exercise: ExerciseEntity)

    @Query("UPDATE exercises SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE exercises SET folderId = :folderId, position = :position WHERE id = :id")
    suspend fun setFolder(id: String, folderId: String?, position: Int)

    @Query("UPDATE exercises SET supportText = :text WHERE id = :id")
    suspend fun setSupportText(id: String, text: String)

    @Query("DELETE FROM exercises WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface QuestionDao {
    @Query("SELECT * FROM questions")
    suspend fun getAll(): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE exerciseId = :exerciseId ORDER BY position ASC")
    fun observeByExercise(exerciseId: String): Flow<List<QuestionEntity>>

    @Query("SELECT * FROM questions WHERE exerciseId = :exerciseId ORDER BY position ASC")
    suspend fun getByExercise(exerciseId: String): List<QuestionEntity>

    @Query("SELECT * FROM questions WHERE id = :id")
    suspend fun getById(id: String): QuestionEntity?

    @Query("UPDATE questions SET mediaCode = :code WHERE id = :id")
    suspend fun setMediaCode(id: String, code: Int?)

    @Insert
    suspend fun insert(question: QuestionEntity)

    @Update
    suspend fun update(question: QuestionEntity)

    @Query("DELETE FROM questions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE questions SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("SELECT COALESCE(MAX(position), -1) FROM questions WHERE exerciseId = :exerciseId")
    suspend fun maxPosition(exerciseId: String): Int

    @Query("SELECT * FROM media WHERE questionId = :questionId")
    suspend fun mediaOfQuestion(questionId: String): List<MediaEntity>

    @Query("SELECT COUNT(*) FROM questions WHERE exerciseId IN (:exerciseIds)")
    suspend fun countByExerciseIds(exerciseIds: List<String>): Int

    @Insert
    suspend fun insertAll(questions: List<QuestionEntity>)
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM media WHERE exerciseId = :exerciseId ORDER BY position ASC, createdAt ASC")
    fun observeByExercise(exerciseId: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE exerciseId = :exerciseId ORDER BY position ASC, createdAt ASC")
    suspend fun getByExercise(exerciseId: String): List<MediaEntity>

    @Query("SELECT * FROM media WHERE id = :id")
    suspend fun getById(id: String): MediaEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM media WHERE questionId = :questionId")
    suspend fun maxPosition(questionId: String): Int

    @Insert
    suspend fun insert(media: MediaEntity)

    @Insert
    suspend fun insertAll(media: List<MediaEntity>)

    @Query("DELETE FROM media WHERE id = :id")
    suspend fun delete(id: String)

    @Query("UPDATE media SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)
}

data class PracticeCount(val signId: String, val count: Int)

const val SIGN_REF_COLUMNS =
    "s.id AS id, s.name AS name, s.folderId AS folderId, f.name AS folderName, " +
        "(SELECT m.title FROM sign_meanings m WHERE m.signId = s.id ORDER BY m.position ASC LIMIT 1) AS firstMeaning, " +
        "(SELECT x.type FROM sign_media x WHERE x.signId = s.id ORDER BY x.position ASC LIMIT 1) AS thumbType, " +
        "(SELECT x.fileName FROM sign_media x WHERE x.signId = s.id ORDER BY x.position ASC LIMIT 1) AS thumbFile"

/** Referência leve a um sinal, com dados para diferenciar sinais homônimos. */
data class SignRef(
    val id: String,
    val name: String,
    val folderId: String,
    val folderName: String,
    val firstMeaning: String?,
    val thumbType: String?,
    val thumbFile: String?
)

data class ComponentMap(val id: String, val componentIds: List<String>)

@Dao
interface SignDao {
    @Query("SELECT * FROM signs WHERE folderId = :folderId ORDER BY createdAt ASC")
    fun observeSigns(folderId: String): Flow<List<SignEntity>>

    @Query("SELECT * FROM signs WHERE folderId = :folderId ORDER BY createdAt ASC")
    suspend fun getSigns(folderId: String): List<SignEntity>

    @Query("SELECT * FROM signs WHERE id = :id")
    suspend fun getSign(id: String): SignEntity?

    @Query("SELECT * FROM signs WHERE id = :id")
    fun observeSign(id: String): Flow<SignEntity?>

    @Query("SELECT * FROM signs WHERE id IN (:ids)")
    suspend fun getSignsByIds(ids: List<String>): List<SignEntity>

    @Query("SELECT id AS id, componentIds AS componentIds FROM signs")
    suspend fun getComponentMaps(): List<ComponentMap>

    @Query("SELECT * FROM sign_media WHERE signId = :signId ORDER BY position ASC, createdAt ASC")
    fun observeMediaOfSign(signId: String): Flow<List<SignMediaEntity>>

    @Query("SELECT * FROM sign_meanings WHERE signId = :signId ORDER BY position ASC")
    fun observeMeaningsOfSign(signId: String): Flow<List<SignMeaningEntity>>

    @Query("SELECT * FROM sign_meanings WHERE signId = :signId ORDER BY position ASC")
    suspend fun getMeaningsOfSign(signId: String): List<SignMeaningEntity>

    @Query(
        "SELECT mm.* FROM sign_meanings mm INNER JOIN signs s ON mm.signId = s.id " +
            "WHERE s.folderId = :folderId ORDER BY mm.position ASC"
    )
    fun observeMeaningsByFolder(folderId: String): Flow<List<SignMeaningEntity>>

    @Query(
        "SELECT mm.* FROM sign_meanings mm INNER JOIN signs s ON mm.signId = s.id " +
            "WHERE s.folderId = :folderId ORDER BY mm.position ASC"
    )
    suspend fun getMeaningsByFolder(folderId: String): List<SignMeaningEntity>

    @Insert
    suspend fun insertMeaning(meaning: SignMeaningEntity)

    @Query("DELETE FROM sign_meanings WHERE signId = :signId")
    suspend fun deleteMeaningsOfSign(signId: String)

    @Query("SELECT " + SIGN_REF_COLUMNS + " FROM signs s INNER JOIN folders f ON s.folderId = f.id ORDER BY s.name COLLATE NOCASE ASC")
    suspend fun getAllRefs(): List<SignRef>

    @Query("SELECT " + SIGN_REF_COLUMNS + " FROM signs s INNER JOIN folders f ON s.folderId = f.id WHERE s.id IN (:ids)")
    suspend fun getRefsByIds(ids: List<String>): List<SignRef>

    @Query(
        "SELECT " + SIGN_REF_COLUMNS + " FROM signs s INNER JOIN folders f ON s.folderId = f.id " +
            "WHERE s.componentIds LIKE '%' || :needle || '%' ORDER BY s.name COLLATE NOCASE ASC"
    )
    suspend fun getDependents(needle: String): List<SignRef>

    @Query("SELECT id FROM signs WHERE id IN (:ids)")
    suspend fun existingIds(ids: List<String>): List<String>

    @Query("UPDATE sign_media SET position = :position WHERE id = :id")
    suspend fun setMediaPositionById(id: String, position: Int)

    @Query(
        "SELECT m.* FROM sign_media m INNER JOIN signs s ON m.signId = s.id " +
            "WHERE s.folderId = :folderId ORDER BY m.position ASC, m.createdAt ASC"
    )
    fun observeMedia(folderId: String): Flow<List<SignMediaEntity>>

    @Query(
        "SELECT m.* FROM sign_media m INNER JOIN signs s ON m.signId = s.id " +
            "WHERE s.folderId = :folderId ORDER BY m.position ASC, m.createdAt ASC"
    )
    suspend fun getMedia(folderId: String): List<SignMediaEntity>

    @Query("SELECT * FROM sign_media WHERE signId = :signId ORDER BY position ASC, createdAt ASC")
    suspend fun getMediaOfSign(signId: String): List<SignMediaEntity>

    @Query("SELECT COUNT(*) FROM signs WHERE folderId IN (:folderIds)")
    suspend fun countByFolders(folderIds: List<String>): Int

    @Query("SELECT id FROM signs WHERE folderId IN (:folderIds)")
    suspend fun idsByFolders(folderIds: List<String>): List<String>

    @Insert
    suspend fun insertSign(sign: SignEntity)

    @Update
    suspend fun updateSign(sign: SignEntity)

    @Query("DELETE FROM signs WHERE id = :id")
    suspend fun deleteSign(id: String)

    @Insert
    suspend fun insertMedia(media: SignMediaEntity)

    @Query("UPDATE sign_media SET position = :position WHERE id = :id")
    suspend fun setMediaPosition(id: String, position: Int)

    @Query("DELETE FROM sign_media WHERE id = :id")
    suspend fun deleteMedia(id: String)

    @Query("UPDATE signs SET learned = :learned, learnedAt = :learnedAt WHERE id = :id")
    suspend fun setLearned(id: String, learned: Boolean, learnedAt: Long?)

    @Query("UPDATE signs SET lastPracticedAt = :at WHERE id = :id")
    suspend fun setPracticed(id: String, at: Long)

    @Query("UPDATE signs SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("SELECT * FROM signs ORDER BY name COLLATE NOCASE ASC")
    fun observeAllSigns(): Flow<List<SignEntity>>

    @Query("SELECT * FROM signs ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAllSigns(): List<SignEntity>

    @Query("SELECT * FROM sign_meanings ORDER BY position ASC")
    suspend fun getAllMeanings(): List<SignMeaningEntity>

    @Query("SELECT * FROM sign_media ORDER BY position ASC, createdAt ASC")
    suspend fun getAllMedia(): List<SignMediaEntity>

    @Query("SELECT DISTINCT signId FROM sign_practice WHERE correct = 0 AND practicedAt >= :since")
    suspend fun signsWithRecentMistakes(since: Long): List<String>

    @Insert
    suspend fun insertPractice(practice: SignPracticeEntity)

    @Query(
        "SELECT p.signId AS signId, COUNT(*) AS count FROM sign_practice p " +
            "INNER JOIN signs s ON p.signId = s.id " +
            "WHERE s.folderId = :folderId AND p.correct = 1 AND p.practicedAt >= :since GROUP BY p.signId"
    )
    fun observePracticeCounts(folderId: String, since: Long): Flow<List<PracticeCount>>
}

data class ModeStats(val modeId: String, val modeKey: String, val materials: Int, val sets: Int, val questions: Int)

data class GrammarSetWithCount(
    @Embedded val set: GrammarSetEntity,
    val questionCount: Int
)

@Dao
interface GrammarDao {
    // ---- modos
    @Query("SELECT * FROM grammar_modes WHERE folderId = :folderId")
    suspend fun getModes(folderId: String): List<GrammarModeEntity>

    @Query("SELECT * FROM grammar_modes WHERE folderId = :folderId AND modeKey = :modeKey")
    suspend fun getMode(folderId: String, modeKey: String): GrammarModeEntity?

    @Query("SELECT * FROM grammar_modes WHERE id = :id")
    suspend fun getModeById(id: String): GrammarModeEntity?

    @Insert
    suspend fun insertMode(mode: GrammarModeEntity)

    @Query(
        "SELECT m.id AS modeId, m.modeKey AS modeKey, " +
            "(SELECT COUNT(*) FROM grammar_materials x WHERE x.modeId = m.id) AS materials, " +
            "(SELECT COUNT(*) FROM grammar_sets x WHERE x.modeId = m.id) AS sets, " +
            "(SELECT COUNT(*) FROM grammar_questions q INNER JOIN grammar_sets s ON q.setId = s.id WHERE s.modeId = m.id) AS questions " +
            "FROM grammar_modes m WHERE m.folderId = :folderId"
    )
    fun observeModeStats(folderId: String): Flow<List<ModeStats>>

    // ---- material
    @Query("SELECT * FROM grammar_materials WHERE modeId = :modeId ORDER BY position ASC, createdAt ASC")
    fun observeMaterials(modeId: String): Flow<List<GrammarMaterialEntity>>

    @Query("SELECT * FROM grammar_materials WHERE modeId = :modeId ORDER BY position ASC, createdAt ASC")
    suspend fun getMaterials(modeId: String): List<GrammarMaterialEntity>

    @Query("SELECT * FROM grammar_materials ORDER BY updatedAt DESC")
    suspend fun getAllMaterials(): List<GrammarMaterialEntity>

    @Query("SELECT * FROM grammar_materials WHERE favorite = 1 ORDER BY updatedAt DESC")
    suspend fun getFavoriteMaterials(): List<GrammarMaterialEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM grammar_materials WHERE modeId = :modeId")
    suspend fun maxMaterialPosition(modeId: String): Int

    @Insert
    suspend fun insertMaterial(material: GrammarMaterialEntity)

    @Update
    suspend fun updateMaterial(material: GrammarMaterialEntity)

    @Query("UPDATE grammar_materials SET position = :position WHERE id = :id")
    suspend fun setMaterialPosition(id: String, position: Int)

    @Query("DELETE FROM grammar_materials WHERE id = :id")
    suspend fun deleteMaterial(id: String)

    @Query("DELETE FROM grammar_materials WHERE modeId = :modeId")
    suspend fun deleteMaterialsOfMode(modeId: String)

    @Query("SELECT COUNT(*) FROM grammar_materials WHERE thumbFile = :file")
    suspend fun countThumb(file: String): Int

    @Query("SELECT thumbFile FROM grammar_materials WHERE thumbFile <> ''")
    suspend fun allThumbFiles(): List<String>

    @Query("SELECT * FROM grammar_materials WHERE id = :id")
    suspend fun getMaterial(id: String): GrammarMaterialEntity?

    @Query("UPDATE grammar_materials SET favorite = :favorite WHERE id = :id")
    suspend fun setMaterialFavorite(id: String, favorite: Boolean)

    // ---- exercícios-base
    @Query(
        "SELECT s.*, (SELECT COUNT(*) FROM grammar_questions q WHERE q.setId = s.id) AS questionCount " +
            "FROM grammar_sets s WHERE s.modeId = :modeId ORDER BY s.position ASC, s.createdAt ASC"
    )
    fun observeSetsWithCount(modeId: String): Flow<List<GrammarSetWithCount>>

    @Query("SELECT * FROM grammar_sets WHERE modeId = :modeId ORDER BY position ASC, createdAt ASC")
    suspend fun getSets(modeId: String): List<GrammarSetEntity>

    @Query("SELECT * FROM grammar_sets WHERE id = :id")
    suspend fun getSet(id: String): GrammarSetEntity?

    @Query("SELECT * FROM grammar_sets WHERE id = :id")
    fun observeSet(id: String): Flow<GrammarSetEntity?>

    @Query("SELECT COALESCE(MAX(position), -1) FROM grammar_sets WHERE modeId = :modeId")
    suspend fun maxSetPosition(modeId: String): Int

    @Insert
    suspend fun insertSet(set: GrammarSetEntity)

    @Update
    suspend fun updateSet(set: GrammarSetEntity)

    @Query("UPDATE grammar_sets SET position = :position WHERE id = :id")
    suspend fun setSetPosition(id: String, position: Int)

    @Query("DELETE FROM grammar_sets WHERE id = :id")
    suspend fun deleteSet(id: String)

    @Query("DELETE FROM grammar_sets WHERE modeId = :modeId")
    suspend fun deleteSetsOfMode(modeId: String)

    // ---- questões
    @Query("SELECT * FROM grammar_questions WHERE setId = :setId ORDER BY position ASC, createdAt ASC")
    fun observeQuestions(setId: String): Flow<List<GrammarQuestionEntity>>

    @Query("SELECT * FROM grammar_questions WHERE setId = :setId ORDER BY position ASC, createdAt ASC")
    suspend fun getQuestions(setId: String): List<GrammarQuestionEntity>

    @Query("SELECT * FROM grammar_questions WHERE id = :id")
    suspend fun getQuestion(id: String): GrammarQuestionEntity?

    @Query(
        "SELECT q.* FROM grammar_questions q INNER JOIN grammar_sets s ON q.setId = s.id " +
            "WHERE s.modeId = :modeId ORDER BY s.position ASC, q.position ASC"
    )
    fun observeQuestionsOfMode(modeId: String): Flow<List<GrammarQuestionEntity>>

    @Query(
        "SELECT q.* FROM grammar_questions q INNER JOIN grammar_sets s ON q.setId = s.id " +
            "WHERE s.modeId = :modeId ORDER BY s.position ASC, q.position ASC"
    )
    suspend fun getQuestionsOfMode(modeId: String): List<GrammarQuestionEntity>

    @Query("SELECT COALESCE(MAX(position), -1) FROM grammar_questions WHERE setId = :setId")
    suspend fun maxQuestionPosition(setId: String): Int

    @Insert
    suspend fun insertQuestion(question: GrammarQuestionEntity)

    @Insert
    suspend fun insertQuestions(questions: List<GrammarQuestionEntity>)

    @Update
    suspend fun updateQuestion(question: GrammarQuestionEntity)

    @Query("UPDATE grammar_questions SET position = :position WHERE id = :id")
    suspend fun setQuestionPosition(id: String, position: Int)

    @Query("DELETE FROM grammar_questions WHERE id = :id")
    suspend fun deleteQuestion(id: String)

    // ---- contagens para a confirmação de exclusão
    @Query(
        "SELECT COUNT(*) FROM grammar_materials x INNER JOIN grammar_modes m ON x.modeId = m.id WHERE m.folderId IN (:folderIds)"
    )
    suspend fun countMaterialsByFolders(folderIds: List<String>): Int

    @Query(
        "SELECT COUNT(*) FROM grammar_sets x INNER JOIN grammar_modes m ON x.modeId = m.id WHERE m.folderId IN (:folderIds)"
    )
    suspend fun countSetsByFolders(folderIds: List<String>): Int

    @Query(
        "SELECT COUNT(*) FROM grammar_questions q INNER JOIN grammar_sets s ON q.setId = s.id " +
            "INNER JOIN grammar_modes m ON s.modeId = m.id WHERE m.folderId IN (:folderIds)"
    )
    suspend fun countQuestionsByFolders(folderIds: List<String>): Int

    @Query("SELECT id FROM grammar_sets WHERE id IN (:ids)")
    suspend fun existingSetIds(ids: List<String>): List<String>

    @Query("SELECT id FROM grammar_materials WHERE id IN (:ids)")
    suspend fun existingMaterialIds(ids: List<String>): List<String>

    @Query("SELECT id FROM grammar_questions WHERE id IN (:ids)")
    suspend fun existingQuestionIds(ids: List<String>): List<String>
}

@Dao
interface TheoryDao {
    @Query("SELECT * FROM theory_blocks WHERE courseId = :courseId AND folderId IS :folderId ORDER BY position ASC, createdAt ASC")
    fun observe(courseId: String, folderId: String?): Flow<List<TheoryBlockEntity>>

    @Query("SELECT * FROM theory_blocks WHERE courseId = :courseId AND folderId IS :folderId ORDER BY position ASC, createdAt ASC")
    suspend fun get(courseId: String, folderId: String?): List<TheoryBlockEntity>

    @Query("SELECT * FROM theory_blocks WHERE courseId = :courseId ORDER BY position ASC, createdAt ASC")
    suspend fun getAllByCourse(courseId: String): List<TheoryBlockEntity>

    @Query("SELECT * FROM theory_blocks WHERE id = :id")
    suspend fun getById(id: String): TheoryBlockEntity?

    @Query("SELECT COALESCE(MAX(position), -1) FROM theory_blocks WHERE courseId = :courseId AND folderId IS :folderId")
    suspend fun maxPosition(courseId: String, folderId: String?): Int

    @Insert
    suspend fun insert(block: TheoryBlockEntity)

    @Update
    suspend fun update(block: TheoryBlockEntity)

    @Query("UPDATE theory_blocks SET position = :position WHERE id = :id")
    suspend fun setPosition(id: String, position: Int)

    @Query("UPDATE theory_blocks SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean)

    @Query("DELETE FROM theory_blocks WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT thumbFile FROM theory_blocks WHERE thumbFile <> ''")
    suspend fun allThumbFiles(): List<String>

    @Query("SELECT COUNT(*) FROM theory_blocks WHERE thumbFile = :file")
    suspend fun countThumb(file: String): Int

    @Query("SELECT * FROM theory_blocks WHERE favorite = 1 ORDER BY updatedAt DESC")
    fun observeFavorites(): Flow<List<TheoryBlockEntity>>
}

@Dao
interface HistoryDao {
    @Insert
    suspend fun insert(session: PracticeSessionEntity)

    @Query("SELECT * FROM practice_sessions ORDER BY finishedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PracticeSessionEntity>>

    @Query("DELETE FROM practice_sessions")
    suspend fun clear()
}
