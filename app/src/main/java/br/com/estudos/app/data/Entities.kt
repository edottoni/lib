package br.com.estudos.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Todos os IDs são UUIDs estáveis (texto). `cover` guarda só o nome do arquivo em filesDir/covers. */
@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val id: String,
    val name: String,
    val cover: String?,
    val position: Int,
    val createdAt: Long
)

@Entity(
    tableName = "folders",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["parentId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId"), Index("parentId")]
)
data class FolderEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    /** null = pasta na raiz do curso. */
    val parentId: String?,
    val name: String,
    val cover: String?,
    val position: Int,
    val createdAt: Long,
    /** "NORMAL" (pasta comum) ou "SIGNS" (pasta de sinais de Libras). */
    val kind: String = "NORMAL",
    /** Organização da lista de sinais (só em pastas SIGNS): CONTEXT, ALPHA, LEARNING ou TYPE. */
    val signOrganization: String = "ALPHA"
)

@Entity(
    tableName = "exercises",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId"), Index("folderId")]
)
data class ExerciseEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    /** null = exercício na raiz do curso. */
    val folderId: String?,
    val name: String,
    val cover: String?,
    val position: Int,
    val sourceFileName: String,
    val createdAt: Long,
    // Configurações próprias (usadas pelo motor de exercícios, Etapa 3).
    val shuffleQuestions: Boolean = true,
    val shuffleOptions: Boolean = true,
    /** "IMMEDIATE" (feedback após cada resposta) ou "END" (só no final). */
    val feedbackMode: String = "IMMEDIATE",
    /** Material de apoio geral do exercício (texto formatado; vazio = sem material). */
    val supportText: String = ""
)

@Entity(
    tableName = "questions",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("exerciseId")]
)
data class QuestionEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val position: Int,
    val text: String,
    val correct: String,
    val wrongAnswers: List<String>,
    /** Dicas já na ordem de exibição ([1dica], [2dica]...). */
    val hints: List<String>,
    val sourceLine: Int,
    /** Número X do código [EX]: liga a questão às mídias E X.* (null = sem mídia/código). */
    val mediaCode: Int? = null
)

/** Foto ou vídeo de uma questão. O arquivo fica em filesDir/media/<exerciseId>/<fileName>. */
@Entity(
    tableName = "media",
    foreignKeys = [
        ForeignKey(
            entity = ExerciseEntity::class,
            parentColumns = ["id"],
            childColumns = ["exerciseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = QuestionEntity::class,
            parentColumns = ["id"],
            childColumns = ["questionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("exerciseId"), Index("questionId")]
)
data class MediaEntity(
    @PrimaryKey val id: String,
    val exerciseId: String,
    val questionId: String,
    /** "IMAGE" ou "VIDEO". */
    val type: String,
    /** Nome do arquivo no armazenamento privado (UUID + extensão). */
    val fileName: String,
    /** Nome original do arquivo, só para exibição. */
    val originalName: String,
    val position: Int,
    val createdAt: Long
)


/** Sinal de Libras cadastrado em uma pasta do tipo SIGNS. */
@Entity(
    tableName = "signs",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("folderId")]
)
data class SignEntity(
    @PrimaryKey val id: String,
    val folderId: String,
    val name: String,
    /** Contexto livre: família, cidades, países... */
    val contextText: String,
    /** "SIMPLE" ou "COMPOUND". */
    val type: String,
    /** Sinais que formam um sinal composto, na ordem. */
    val componentIds: List<String>,
    /** Um sinal recém-cadastrado NÃO conta como aprendido. */
    val learned: Boolean,
    val learnedAt: Long?,
    val lastPracticedAt: Long?,
    val createdAt: Long,
    /** Observações pessoais gerais do sinal. */
    val notes: String = "",
    val favorite: Boolean = false
)

/** Foto ou vídeo de um sinal. Arquivo em filesDir/media/<signId>/<fileName>. */
@Entity(
    tableName = "sign_media",
    foreignKeys = [
        ForeignKey(
            entity = SignEntity::class,
            parentColumns = ["id"],
            childColumns = ["signId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("signId")]
)
data class SignMediaEntity(
    @PrimaryKey val id: String,
    val signId: String,
    /** "IMAGE" ou "VIDEO". */
    val type: String,
    val fileName: String,
    val originalName: String,
    val position: Int,
    val createdAt: Long
)

/** Uma resposta na prática; `correct` = acertou de primeira. Alimenta a barra de nível. */
@Entity(
    tableName = "sign_practice",
    foreignKeys = [
        ForeignKey(
            entity = SignEntity::class,
            parentColumns = ["id"],
            childColumns = ["signId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("signId")]
)
data class SignPracticeEntity(
    @PrimaryKey val id: String,
    val signId: String,
    val practicedAt: Long,
    val correct: Boolean
)


/** Um significado de um sinal: cada um com definição, exemplos e classificações gramaticais próprias. */
@Entity(
    tableName = "sign_meanings",
    foreignKeys = [
        ForeignKey(
            entity = SignEntity::class,
            parentColumns = ["id"],
            childColumns = ["signId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("signId")]
)
data class SignMeaningEntity(
    @PrimaryKey val id: String,
    val signId: String,
    val position: Int,
    /** Nome ou descrição curta do significado. */
    val title: String,
    val definition: String,
    val examples: List<String>,
    /** Códigos das classificações gramaticais separados por ";" (0 = Outro é uma classificação válida). */
    val classCodes: String,
    val notes: String
)

// ----------------------------------------------------------------------------- Gramática da Libras

/** Modo de uma pasta de gramática: modeKey = "BASIC" ou "SPACE". Há exatamente um de cada por pasta. */
@Entity(
    tableName = "grammar_modes",
    foreignKeys = [
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["folderId", "modeKey"], unique = true)]
)
data class GrammarModeEntity(
    @PrimaryKey val id: String,
    val folderId: String,
    val modeKey: String,
    val createdAt: Long
)

/** Bloco do material de estudo: type = TITLE, TEXT, LINK ou VIDEO. */
@Entity(
    tableName = "grammar_materials",
    foreignKeys = [
        ForeignKey(
            entity = GrammarModeEntity::class,
            parentColumns = ["id"],
            childColumns = ["modeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("modeId")]
)
data class GrammarMaterialEntity(
    @PrimaryKey val id: String,
    val modeId: String,
    val type: String,
    val title: String,
    val content: String,
    val url: String,
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long,
    /** Vídeo: ID do YouTube, miniatura guardada no aparelho (nome do arquivo) e se o título foi digitado. */
    val videoId: String = "",
    val thumbFile: String = "",
    val titleManual: Boolean = false,
    val favorite: Boolean = false
)

/** Exercício-base: difficulty = EASY, MEDIUM ou HARD. */
@Entity(
    tableName = "grammar_sets",
    foreignKeys = [
        ForeignKey(
            entity = GrammarModeEntity::class,
            parentColumns = ["id"],
            childColumns = ["modeId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("modeId")]
)
data class GrammarSetEntity(
    @PrimaryKey val id: String,
    val modeId: String,
    val name: String,
    val difficulty: String,
    val position: Int,
    val shuffleQuestions: Boolean,
    /** Quantidade-alvo informada ao criar (gera rascunhos); opcional. */
    val targetCount: Int?,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Questão gramatical. Peças, respostas aceitas, referentes e relações ficam em colunas de texto
 * com serialização própria e estável (veja GrammarCodec), sempre ligadas por IDs, nunca por rótulos.
 */
@Entity(
    tableName = "grammar_questions",
    foreignKeys = [
        ForeignKey(
            entity = GrammarSetEntity::class,
            parentColumns = ["id"],
            childColumns = ["setId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("setId")]
)
data class GrammarQuestionEntity(
    @PrimaryKey val id: String,
    val setId: String,
    val position: Int,
    val sentence: String,
    val instruction: String,
    val explanation: String,
    val hints: List<String>,
    val ownerNote: String,
    val piecesData: String,
    val answersData: String,
    val evalSequence: Boolean,
    /** NONE, ZONES, RELATIVE ou FREE. */
    val spaceMode: String,
    val evalSpace: Boolean,
    val referentsData: String,
    val relationsData: String,
    val spaceRule: String,
    val createdAt: Long,
    val updatedAt: Long
)


// ----------------------------------------------------------------------------- Teoria e histórico

/**
 * Bloco de conteúdo da área Teoria: texto formatado (type = TEXT) ou vídeo do YouTube (type = VIDEO).
 * O vídeo guarda título e miniatura no aparelho e nunca é reproduzido dentro do app.
 */
@Entity(
    tableName = "theory_blocks",
    foreignKeys = [
        ForeignKey(
            entity = CourseEntity::class,
            parentColumns = ["id"],
            childColumns = ["courseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("courseId"), Index("folderId")]
)
data class TheoryBlockEntity(
    @PrimaryKey val id: String,
    val courseId: String,
    /** null = direto na raiz da Teoria. */
    val folderId: String?,
    val type: String,
    val title: String,
    /** Texto formatado no código LIBTEXTO (veja RichCodec). */
    val content: String,
    val url: String,
    val videoId: String,
    val thumbFile: String,
    val titleManual: Boolean,
    val favorite: Boolean,
    val position: Int,
    val createdAt: Long,
    val updatedAt: Long
)

/** Resumo de uma prática concluída (histórico). */
@Entity(tableName = "practice_sessions")
data class PracticeSessionEntity(
    @PrimaryKey val id: String,
    /** "SIGNS", "GRAMMAR" ou "EXERCISE". */
    val area: String,
    val title: String,
    val finishedAt: Long,
    val total: Int,
    val correct: Int,
    val wrong: Int
)
