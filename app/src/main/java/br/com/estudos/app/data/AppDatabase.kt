package br.com.estudos.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.domain.lib.LegacyMaterial
import br.com.estudos.app.domain.video.YouTubeUrl

@Database(
    entities = [
        CourseEntity::class,
        FolderEntity::class,
        ExerciseEntity::class,
        QuestionEntity::class,
        MediaEntity::class,
        SignEntity::class,
        SignMediaEntity::class,
        SignPracticeEntity::class,
        SignMeaningEntity::class,
        GrammarModeEntity::class,
        GrammarMaterialEntity::class,
        GrammarSetEntity::class,
        GrammarQuestionEntity::class,
        TheoryBlockEntity::class,
        PracticeSessionEntity::class
    ],
    version = 5,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun courseDao(): CourseDao
    abstract fun folderDao(): FolderDao
    abstract fun exerciseDao(): ExerciseDao
    abstract fun questionDao(): QuestionDao
    abstract fun mediaDao(): MediaDao
    abstract fun signDao(): SignDao
    abstract fun grammarDao(): GrammarDao
    abstract fun theoryDao(): TheoryDao
    abstract fun historyDao(): HistoryDao

    companion object {
        /** v1 -> v2: código de mídia nas questões e tabela de mídias. Nenhum dado é apagado. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE questions ADD COLUMN mediaCode INTEGER")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS media (" +
                        "id TEXT NOT NULL, " +
                        "exerciseId TEXT NOT NULL, " +
                        "questionId TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "fileName TEXT NOT NULL, " +
                        "originalName TEXT NOT NULL, " +
                        "position INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(exerciseId) REFERENCES exercises(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(questionId) REFERENCES questions(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_exerciseId ON media (exerciseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_media_questionId ON media (questionId)")
            }
        }

        /** v2 -> v3: pastas de sinais (Libras), sinais, mídias dos sinais e histórico de prática. Nenhum dado é apagado. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE folders ADD COLUMN kind TEXT NOT NULL DEFAULT 'NORMAL'")
                db.execSQL("ALTER TABLE folders ADD COLUMN signOrganization TEXT NOT NULL DEFAULT 'ALPHA'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS signs (" +
                        "id TEXT NOT NULL, " +
                        "folderId TEXT NOT NULL, " +
                        "name TEXT NOT NULL, " +
                        "contextText TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "componentIds TEXT NOT NULL, " +
                        "learned INTEGER NOT NULL, " +
                        "learnedAt INTEGER, " +
                        "lastPracticedAt INTEGER, " +
                        "createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(folderId) REFERENCES folders(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_signs_folderId ON signs (folderId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sign_media (" +
                        "id TEXT NOT NULL, " +
                        "signId TEXT NOT NULL, " +
                        "type TEXT NOT NULL, " +
                        "fileName TEXT NOT NULL, " +
                        "originalName TEXT NOT NULL, " +
                        "position INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(signId) REFERENCES signs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sign_media_signId ON sign_media (signId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sign_practice (" +
                        "id TEXT NOT NULL, " +
                        "signId TEXT NOT NULL, " +
                        "practicedAt INTEGER NOT NULL, " +
                        "correct INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(signId) REFERENCES signs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sign_practice_signId ON sign_practice (signId)")
            }
        }

        /**
         * v3 -> v4: significados/classificações/observações dos sinais e a Gramática da Libras
         * (modos, material, exercícios-base e questões). Nenhum dado existente é apagado.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE signs ADD COLUMN notes TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sign_meanings (" +
                        "id TEXT NOT NULL, signId TEXT NOT NULL, position INTEGER NOT NULL, " +
                        "title TEXT NOT NULL, definition TEXT NOT NULL, examples TEXT NOT NULL, " +
                        "classCodes TEXT NOT NULL, notes TEXT NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(signId) REFERENCES signs(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_sign_meanings_signId ON sign_meanings (signId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS grammar_modes (" +
                        "id TEXT NOT NULL, folderId TEXT NOT NULL, modeKey TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(folderId) REFERENCES folders(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_grammar_modes_folderId_modeKey ON grammar_modes (folderId, modeKey)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS grammar_materials (" +
                        "id TEXT NOT NULL, modeId TEXT NOT NULL, type TEXT NOT NULL, title TEXT NOT NULL, " +
                        "content TEXT NOT NULL, url TEXT NOT NULL, position INTEGER NOT NULL, " +
                        "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(modeId) REFERENCES grammar_modes(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_grammar_materials_modeId ON grammar_materials (modeId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS grammar_sets (" +
                        "id TEXT NOT NULL, modeId TEXT NOT NULL, name TEXT NOT NULL, difficulty TEXT NOT NULL, " +
                        "position INTEGER NOT NULL, shuffleQuestions INTEGER NOT NULL, targetCount INTEGER, " +
                        "createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(modeId) REFERENCES grammar_modes(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_grammar_sets_modeId ON grammar_sets (modeId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS grammar_questions (" +
                        "id TEXT NOT NULL, setId TEXT NOT NULL, position INTEGER NOT NULL, sentence TEXT NOT NULL, " +
                        "instruction TEXT NOT NULL, explanation TEXT NOT NULL, hints TEXT NOT NULL, ownerNote TEXT NOT NULL, " +
                        "piecesData TEXT NOT NULL, answersData TEXT NOT NULL, evalSequence INTEGER NOT NULL, " +
                        "spaceMode TEXT NOT NULL, evalSpace INTEGER NOT NULL, referentsData TEXT NOT NULL, " +
                        "relationsData TEXT NOT NULL, spaceRule TEXT NOT NULL, createdAt INTEGER NOT NULL, " +
                        "updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(setId) REFERENCES grammar_sets(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_grammar_questions_setId ON grammar_questions (setId)")
            }
        }

        /** Cria (se não existirem) as três áreas fixas e suas pastas internas. Seguro de repetir. */
        fun ensureFixedAreas(db: SupportSQLiteDatabase) {
            val now = System.currentTimeMillis()
            db.execSQL(
                "INSERT OR IGNORE INTO courses (id, name, cover, position, createdAt) VALUES " +
                    "('${FixedAreas.SIGNS_COURSE}', 'Sinais', NULL, 0, $now), " +
                    "('${FixedAreas.GRAMMAR_COURSE}', 'Gramática', NULL, 1, $now), " +
                    "('${FixedAreas.THEORY_COURSE}', 'Teoria', NULL, 2, $now)"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO folders (id, courseId, parentId, name, cover, position, createdAt, kind, signOrganization) VALUES " +
                    "('${FixedAreas.SIGNS_FOLDER}', '${FixedAreas.SIGNS_COURSE}', NULL, 'Sinais', NULL, 0, $now, 'SIGNS', 'ALPHA'), " +
                    "('${FixedAreas.GRAMMAR_FOLDER}', '${FixedAreas.GRAMMAR_COURSE}', NULL, 'Gramática', NULL, 0, $now, 'GRAMMAR', 'ALPHA')"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO grammar_modes (id, folderId, modeKey, createdAt) VALUES " +
                    "('${FixedAreas.GRAMMAR_BASIC_MODE}', '${FixedAreas.GRAMMAR_FOLDER}', 'BASIC', $now), " +
                    "('${FixedAreas.GRAMMAR_SPACE_MODE}', '${FixedAreas.GRAMMAR_FOLDER}', 'SPACE', $now)"
            )
        }

        /**
         * v4 -> v5 (Lib): três áreas fixas (Sinais, Gramática, Teoria), vídeos do YouTube com miniatura/título,
         * texto formatado, favoritos, histórico e material de apoio dos exercícios.
         * Regras de migração (nada é apagado, só reorganizado):
         *  - todas as pastas de sinais antigas viram UMA biblioteca em Sinais (o nome da pasta antiga vira o
         *    contexto dos sinais que estavam sem contexto, se havia mais de uma pasta);
         *  - todas as pastas de gramática antigas são mescladas nos dois modos de Gramática;
         *  - cada curso antigo vira uma pasta dentro de Teoria (mesmo nome, capa, ordem), com suas pastas e exercícios;
         *  - materiais Título e Link da gramática viram Texto formatado; Vídeos ganham o ID do YouTube.
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE signs ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE exercises ADD COLUMN supportText TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grammar_materials ADD COLUMN videoId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grammar_materials ADD COLUMN thumbFile TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE grammar_materials ADD COLUMN titleManual INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE grammar_materials ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS theory_blocks (" +
                        "id TEXT NOT NULL, courseId TEXT NOT NULL, folderId TEXT, type TEXT NOT NULL, " +
                        "title TEXT NOT NULL, content TEXT NOT NULL, url TEXT NOT NULL, videoId TEXT NOT NULL, " +
                        "thumbFile TEXT NOT NULL, titleManual INTEGER NOT NULL, favorite INTEGER NOT NULL, " +
                        "position INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "PRIMARY KEY(id), " +
                        "FOREIGN KEY(courseId) REFERENCES courses(id) ON UPDATE NO ACTION ON DELETE CASCADE, " +
                        "FOREIGN KEY(folderId) REFERENCES folders(id) ON UPDATE NO ACTION ON DELETE CASCADE)"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_theory_blocks_courseId ON theory_blocks (courseId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_theory_blocks_folderId ON theory_blocks (folderId)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS practice_sessions (" +
                        "id TEXT NOT NULL, area TEXT NOT NULL, title TEXT NOT NULL, finishedAt INTEGER NOT NULL, " +
                        "total INTEGER NOT NULL, correct INTEGER NOT NULL, wrong INTEGER NOT NULL, PRIMARY KEY(id))"
                )

                ensureFixedAreas(db)
                val fixedCourses = "'${FixedAreas.SIGNS_COURSE}', '${FixedAreas.GRAMMAR_COURSE}', '${FixedAreas.THEORY_COURSE}'"

                // Sinais: todas as pastas antigas -> biblioteca única
                val oldSignFolders = "SELECT id FROM folders WHERE kind = 'SIGNS' AND id <> '${FixedAreas.SIGNS_FOLDER}'"
                db.execSQL(
                    "UPDATE signs SET contextText = (SELECT f.name FROM folders f WHERE f.id = signs.folderId) " +
                        "WHERE contextText = '' AND folderId IN ($oldSignFolders) AND (SELECT COUNT(*) FROM ($oldSignFolders)) > 1"
                )
                db.execSQL("UPDATE signs SET folderId = '${FixedAreas.SIGNS_FOLDER}' WHERE folderId IN ($oldSignFolders)")
                db.execSQL("DELETE FROM folders WHERE kind = 'SIGNS' AND id <> '${FixedAreas.SIGNS_FOLDER}'")

                // Gramática: mescla materiais e exercícios nos dois modos fixos
                val oldModes = "SELECT id FROM grammar_modes WHERE folderId <> '${FixedAreas.GRAMMAR_FOLDER}'"
                val targetMode = "CASE (SELECT m.modeKey FROM grammar_modes m WHERE m.id = %s.modeId) " +
                    "WHEN 'SPACE' THEN '${FixedAreas.GRAMMAR_SPACE_MODE}' ELSE '${FixedAreas.GRAMMAR_BASIC_MODE}' END"
                db.execSQL("UPDATE grammar_materials SET modeId = ${targetMode.format("grammar_materials")} WHERE modeId IN ($oldModes)")
                db.execSQL("UPDATE grammar_sets SET modeId = ${targetMode.format("grammar_sets")} WHERE modeId IN ($oldModes)")
                db.execSQL("DELETE FROM folders WHERE kind = 'GRAMMAR' AND id <> '${FixedAreas.GRAMMAR_FOLDER}'")

                // Teoria: cada curso antigo vira uma pasta
                db.execSQL(
                    "INSERT INTO folders (id, courseId, parentId, name, cover, position, createdAt, kind, signOrganization) " +
                        "SELECT c.id, '${FixedAreas.THEORY_COURSE}', NULL, c.name, c.cover, c.position, c.createdAt, 'NORMAL', 'ALPHA' " +
                        "FROM courses c WHERE c.id NOT IN ($fixedCourses)"
                )
                db.execSQL("UPDATE folders SET parentId = courseId WHERE parentId IS NULL AND courseId NOT IN ($fixedCourses)")
                db.execSQL("UPDATE exercises SET folderId = courseId WHERE folderId IS NULL AND courseId NOT IN ($fixedCourses)")
                db.execSQL("UPDATE folders SET courseId = '${FixedAreas.THEORY_COURSE}' WHERE courseId NOT IN ($fixedCourses)")
                db.execSQL("UPDATE exercises SET courseId = '${FixedAreas.THEORY_COURSE}' WHERE courseId NOT IN ($fixedCourses)")
                db.execSQL("DELETE FROM courses WHERE id NOT IN ($fixedCourses)")

                convertLegacyMaterials(db)
            }
        }

        private fun convertLegacyMaterials(db: SupportSQLiteDatabase) {
            class Row(val id: String, val code: String)
            val converted = mutableListOf<Row>()
            db.query("SELECT id, type, title, content, url FROM grammar_materials WHERE type IN ('TITLE', 'LINK')").use { c ->
                while (c.moveToNext()) {
                    converted.add(Row(c.getString(0), LegacyMaterial.toCode(c.getString(1), c.getString(2), c.getString(3), c.getString(4))))
                }
            }
            converted.forEach {
                db.execSQL("UPDATE grammar_materials SET type = 'TEXT', content = ?, url = '' WHERE id = ?", arrayOf<Any?>(it.code, it.id))
            }
            class Video(val id: String, val videoId: String, val manual: Boolean)
            val videos = mutableListOf<Video>()
            db.query("SELECT id, url, title FROM grammar_materials WHERE type = 'VIDEO'").use { c ->
                while (c.moveToNext()) {
                    val ref = YouTubeUrl.parse(c.getString(1))
                    videos.add(Video(c.getString(0), ref?.id.orEmpty(), c.getString(2).isNotBlank()))
                }
            }
            videos.forEach {
                db.execSQL(
                    "UPDATE grammar_materials SET videoId = ?, titleManual = ? WHERE id = ?",
                    arrayOf<Any?>(it.videoId, if (it.manual) 1 else 0, it.id)
                )
            }
        }

        // Ao alterar o modelo de novo: aumente `version`, registre o Migration aqui
        // e confira os esquemas exportados em app/schemas.
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "estudos.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .addCallback(object : RoomDatabase.Callback() {
                    // Roda toda vez que o banco abre (instalação nova ou atualizada): garante as áreas fixas.
                    override fun onOpen(db: SupportSQLiteDatabase) {
                        ensureFixedAreas(db)
                    }
                })
                .build()
    }
}
