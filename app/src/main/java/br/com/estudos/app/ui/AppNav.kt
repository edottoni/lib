package br.com.estudos.app.ui

import android.os.Bundle
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import br.com.estudos.app.StudyApp
import br.com.estudos.app.domain.lib.FixedAreas
import br.com.estudos.app.ui.browse.BrowseScreen
import br.com.estudos.app.ui.browse.BrowseViewModel
import br.com.estudos.app.ui.exercise.ExerciseScreen
import br.com.estudos.app.ui.exercise.ExerciseViewModel
import br.com.estudos.app.ui.grammar.GrammarEditScreen
import br.com.estudos.app.ui.grammar.GrammarEditViewModel
import br.com.estudos.app.ui.grammar.GrammarHomeScreen
import br.com.estudos.app.ui.grammar.GrammarHomeViewModel
import br.com.estudos.app.ui.grammar.GrammarMaterialScreen
import br.com.estudos.app.ui.grammar.GrammarMaterialViewModel
import br.com.estudos.app.ui.grammar.GrammarModeScreen
import br.com.estudos.app.ui.grammar.GrammarPlayScreen
import br.com.estudos.app.ui.grammar.GrammarPlayViewModel
import br.com.estudos.app.ui.grammar.GrammarPracticeSetupScreen
import br.com.estudos.app.ui.grammar.GrammarPracticeSetupViewModel
import br.com.estudos.app.ui.grammar.GrammarQuestionsScreen
import br.com.estudos.app.ui.grammar.GrammarQuestionsViewModel
import br.com.estudos.app.ui.grammar.GrammarSetsScreen
import br.com.estudos.app.ui.grammar.GrammarSetsViewModel
import br.com.estudos.app.ui.help.HelpScreen
import br.com.estudos.app.ui.home.HomeViewModel
import br.com.estudos.app.domain.extras.ReviewQueue
import br.com.estudos.app.ui.extras.FavoritesScreen
import br.com.estudos.app.ui.extras.FavoritesViewModel
import br.com.estudos.app.ui.extras.HistoryScreen
import br.com.estudos.app.ui.extras.HistoryViewModel
import br.com.estudos.app.ui.extras.ReviewScreen
import br.com.estudos.app.ui.extras.ReviewViewModel
import br.com.estudos.app.ui.extras.SearchScreen
import br.com.estudos.app.ui.extras.SearchViewModel
import br.com.estudos.app.ui.home.LibHomeScreen
import br.com.estudos.app.ui.home.LibHomeViewModel
import br.com.estudos.app.ui.home.TransferScreen
import br.com.estudos.app.ui.play.PlayScreen
import br.com.estudos.app.ui.play.PlayViewModel
import br.com.estudos.app.ui.rich.RichEditScreen
import br.com.estudos.app.ui.rich.RichEditViewModel
import br.com.estudos.app.ui.rich.RichTarget
import br.com.estudos.app.ui.signs.PracticeScreen
import br.com.estudos.app.ui.signs.PracticeViewModel
import br.com.estudos.app.ui.signs.SignDetailScreen
import br.com.estudos.app.ui.signs.SignDetailViewModel
import br.com.estudos.app.ui.signs.SignEditScreen
import br.com.estudos.app.ui.signs.SignEditViewModel
import br.com.estudos.app.ui.signs.SignsScreen
import br.com.estudos.app.ui.signs.SignsViewModel

object Routes {
    const val HOME = "home"
    const val TRANSFER = "transfer"
    const val HELP = "help"
    const val FAVORITES = "favorites"
    const val SEARCH = "search"
    const val HISTORY = "history"
    const val REVIEW = "review"
    const val BROWSE = "browse/{courseId}?folderId={folderId}"
    const val EXERCISE = "exercise/{exerciseId}"
    const val PLAY = "play/{exerciseId}"
    const val SIGNS = "signs/{folderId}"
    const val SIGN_EDIT = "signedit/{folderId}?signId={signId}"
    const val PRACTICE = "practice/{folderId}"
    const val SIGN_DETAIL = "signdetail/{signId}"
    const val GRAMMAR = "gram/{folderId}"
    const val GRAMMAR_MODE = "grammode/{folderId}/{mode}"
    const val GRAMMAR_MATERIAL = "grammat/{folderId}/{mode}"
    const val GRAMMAR_SETS = "gramsets/{folderId}/{mode}"
    const val GRAMMAR_QUESTIONS = "gramq/{setId}"
    const val GRAMMAR_EDIT = "gramedit/{setId}?questionId={questionId}"
    const val GRAMMAR_PRACTICE = "grampractice/{folderId}/{mode}"
    const val GRAMMAR_PLAY = "gramplay/{folderId}/{mode}?setId={setId}&easy={easy}&medium={medium}&hard={hard}&retry={retry}"
    const val RICH = "richedit/{target}?id={id}&folder={folder}&mode={mode}"

    fun browse(courseId: String, folderId: String? = null): String =
        if (folderId == null) "browse/$courseId" else "browse/$courseId?folderId=$folderId"

    fun exercise(exerciseId: String): String = "exercise/$exerciseId"
    fun play(exerciseId: String): String = "play/$exerciseId"
    fun signs(folderId: String): String = "signs/$folderId"
    fun signEdit(folderId: String, signId: String? = null): String =
        if (signId == null) "signedit/$folderId" else "signedit/$folderId?signId=$signId"

    fun practice(folderId: String): String = "practice/$folderId"
    fun signDetail(signId: String): String = "signdetail/$signId"
    fun grammar(folderId: String): String = "gram/$folderId"
    fun grammarMode(folderId: String, mode: String): String = "grammode/$folderId/$mode"
    fun grammarMaterial(folderId: String, mode: String): String = "grammat/$folderId/$mode"
    fun grammarSets(folderId: String, mode: String): String = "gramsets/$folderId/$mode"
    fun grammarQuestions(setId: String): String = "gramq/$setId"
    fun grammarEdit(setId: String, questionId: String? = null): String =
        if (questionId == null) "gramedit/$setId" else "gramedit/$setId?questionId=$questionId"

    fun grammarPractice(folderId: String, mode: String): String = "grampractice/$folderId/$mode"
    fun grammarPlay(folderId: String, mode: String, setId: String?, easy: Int, medium: Int, hard: Int, retry: Boolean): String =
        "gramplay/$folderId/$mode?" + (if (setId != null) "setId=$setId&" else "") + "easy=$easy&medium=$medium&hard=$hard&retry=$retry"

    fun rich(target: RichTarget, id: String?, folder: String?, mode: String?): String {
        val params = mutableListOf<String>()
        if (id != null) params.add("id=$id")
        if (folder != null) params.add("folder=$folder")
        if (mode != null) params.add("mode=$mode")
        return "richedit/${target.name}" + if (params.isEmpty()) "" else "?" + params.joinToString("&")
    }
}

private val TABS = listOf("🏠" to "Início", "🤟" to "Sinais", "📖" to "Gramática", "🎓" to "Teoria")

/** Índice da aba (0 a 3) quando a tela atual é a raiz de uma área; -1 nas telas internas (sem barra inferior). */
private fun tabOf(route: String?, args: Bundle?): Int = when (route) {
    Routes.HOME -> 0
    Routes.SIGNS -> if (args?.getString("folderId") == FixedAreas.SIGNS_FOLDER) 1 else -1
    Routes.GRAMMAR -> if (args?.getString("folderId") == FixedAreas.GRAMMAR_FOLDER) 2 else -1
    Routes.BROWSE ->
        if (args?.getString("courseId") == FixedAreas.THEORY_COURSE && args.getString("folderId") == null) 3 else -1
    else -> -1
}

@Composable
fun AppNav(app: StudyApp) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val tab = tabOf(entry?.destination?.route, entry?.arguments)

    fun openTab(index: Int) {
        val destination = when (index) {
            0 -> Routes.HOME
            1 -> Routes.signs(FixedAreas.SIGNS_FOLDER)
            2 -> Routes.grammar(FixedAreas.GRAMMAR_FOLDER)
            else -> Routes.browse(FixedAreas.THEORY_COURSE)
        }
        nav.navigate(destination) {
            popUpTo(Routes.HOME) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (tab >= 0) {
                NavigationBar {
                    TABS.forEachIndexed { index, (icon, label) ->
                        NavigationBarItem(
                            selected = tab == index,
                            onClick = { openTab(index) },
                            icon = { Text(icon) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    ) { inner ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(PaddingValues(bottom = inner.calculateBottomPadding()))
        ) {
            composable(Routes.HOME) {
                val vm = viewModel<LibHomeViewModel>(
                    factory = VmFactory { LibHomeViewModel(app, app.repository, app.signRepository, app.theoryRepository, app.extrasRepository) }
                )
                LibHomeScreen(
                    vm = vm,
                    onOpenTab = { openTab(it) },
                    onOpenSign = { id -> nav.navigate(Routes.signDetail(id)) },
                    onPractice = { nav.navigate(Routes.practice(FixedAreas.SIGNS_FOLDER)) },
                    onTransfer = { nav.navigate(Routes.TRANSFER) },
                    onHelp = { nav.navigate(Routes.HELP) },
                    onOpenFavorites = { nav.navigate(Routes.FAVORITES) },
                    onOpenSearch = { nav.navigate(Routes.SEARCH) },
                    onOpenHistory = { nav.navigate(Routes.HISTORY) },
                    onOpenReview = { nav.navigate(Routes.REVIEW) },
                    onPracticeSign = { id -> nav.navigate(Routes.practice(ReviewQueue.practiceOne(id))) }
                )
            }
            composable(Routes.REVIEW) {
                val vm = viewModel<ReviewViewModel>(factory = VmFactory { ReviewViewModel(app.extrasRepository) })
                ReviewScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onOpenSign = { id -> nav.navigate(Routes.signDetail(id)) },
                    onPracticeAll = { nav.navigate(Routes.practice(ReviewQueue.PRACTICE_REVIEW)) }
                )
            }
            composable(Routes.FAVORITES) {
                val vm = viewModel<FavoritesViewModel>(factory = VmFactory { FavoritesViewModel(app.extrasRepository) })
                FavoritesScreen(vm = vm, onBack = { nav.popBackStack() }, onOpen = { route -> nav.navigate(route) })
            }
            composable(Routes.SEARCH) {
                val vm = viewModel<SearchViewModel>(factory = VmFactory { SearchViewModel(app.extrasRepository) })
                SearchScreen(vm = vm, onBack = { nav.popBackStack() }, onOpen = { route -> nav.navigate(route) })
            }
            composable(Routes.HISTORY) {
                val vm = viewModel<HistoryViewModel>(factory = VmFactory { HistoryViewModel(app.extrasRepository) })
                HistoryScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.TRANSFER) {
                val vm = viewModel<HomeViewModel>(factory = VmFactory { HomeViewModel(app, app.repository) })
                TransferScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.BROWSE,
                arguments = listOf(
                    navArgument("courseId") { type = NavType.StringType },
                    navArgument("folderId") {
                        type = NavType.StringType
                        nullable = true
                        defaultValue = null
                    }
                )
            ) { e ->
                val courseId = e.arguments?.getString("courseId").orEmpty()
                val folderId = e.arguments?.getString("folderId")
                val vm = viewModel<BrowseViewModel>(
                    factory = VmFactory { BrowseViewModel(app, app.repository, app.theoryRepository, courseId, folderId) }
                )
                BrowseScreen(
                    vm = vm,
                    isCourseRoot = folderId == null,
                    showBack = folderId != null,
                    onBack = { nav.popBackStack() },
                    onOpenFolder = { id -> nav.navigate(Routes.browse(courseId, id)) },
                    onOpenExercise = { id -> nav.navigate(Routes.exercise(id)) },
                    onEditText = { id -> nav.navigate(Routes.rich(RichTarget.THEORY, id, folderId, null)) }
                )
            }
            composable(
                route = Routes.EXERCISE,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType })
            ) { e ->
                val exerciseId = e.arguments?.getString("exerciseId").orEmpty()
                val vm = viewModel<ExerciseViewModel>(factory = VmFactory { ExerciseViewModel(app, app.repository, exerciseId) })
                ExerciseScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onStart = { id -> nav.navigate(Routes.play(id)) },
                    onEditSupport = { nav.navigate(Routes.rich(RichTarget.SUPPORT, exerciseId, null, null)) }
                )
            }
            composable(
                route = Routes.PLAY,
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType })
            ) { e ->
                val exerciseId = e.arguments?.getString("exerciseId").orEmpty()
                val vm = viewModel<PlayViewModel>(factory = VmFactory { PlayViewModel(app.repository, exerciseId) })
                PlayScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.RICH,
                arguments = listOf(
                    navArgument("target") { type = NavType.StringType },
                    navArgument("id") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("folder") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("mode") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { e ->
                val target = runCatching { RichTarget.valueOf(e.arguments?.getString("target").orEmpty()) }.getOrDefault(RichTarget.THEORY)
                val id = e.arguments?.getString("id")
                val folder = e.arguments?.getString("folder")
                val mode = e.arguments?.getString("mode")
                val vm = viewModel<RichEditViewModel>(
                    factory = VmFactory {
                        RichEditViewModel(app, app.repository, app.theoryRepository, app.grammarRepository, target, id, folder, mode)
                    }
                )
                val heading = when (target) {
                    RichTarget.THEORY -> "Texto da Teoria"
                    RichTarget.GRAMMAR -> "Texto da Gramática"
                    RichTarget.SUPPORT -> "Material de apoio"
                }
                RichEditScreen(vm = vm, heading = heading, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.SIGNS,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val vm = viewModel<SignsViewModel>(
                    factory = VmFactory { SignsViewModel(app, app.repository, app.signRepository, folderId) }
                )
                SignsScreen(
                    vm = vm,
                    showBack = folderId != FixedAreas.SIGNS_FOLDER,
                    onBack = { nav.popBackStack() },
                    onAdd = { nav.navigate(Routes.signEdit(folderId)) },
                    onOpen = { id -> nav.navigate(Routes.signDetail(id)) },
                    onEdit = { id -> nav.navigate(Routes.signEdit(folderId, id)) },
                    onPractice = { nav.navigate(Routes.practice(folderId)) }
                )
            }
            composable(
                route = Routes.SIGN_EDIT,
                arguments = listOf(
                    navArgument("folderId") { type = NavType.StringType },
                    navArgument("signId") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val signId = e.arguments?.getString("signId")
                val vm = viewModel<SignEditViewModel>(
                    factory = VmFactory { SignEditViewModel(app, app.signRepository, folderId, signId) }
                )
                SignEditScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.SIGN_DETAIL,
                arguments = listOf(navArgument("signId") { type = NavType.StringType })
            ) { e ->
                val signId = e.arguments?.getString("signId").orEmpty()
                val vm = viewModel<SignDetailViewModel>(factory = VmFactory { SignDetailViewModel(app.signRepository, signId) })
                SignDetailScreen(
                    vm = vm,
                    onBack = { nav.popBackStack() },
                    onEdit = { folderId, id -> nav.navigate(Routes.signEdit(folderId, id)) },
                    onOpenSign = { id -> nav.navigate(Routes.signDetail(id)) }
                )
            }
            composable(
                route = Routes.PRACTICE,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val vm = viewModel<PracticeViewModel>(
                    factory = VmFactory { PracticeViewModel(app.repository, app.signRepository, folderId, app.extrasRepository) }
                )
                PracticeScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.GRAMMAR,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val vm = viewModel<GrammarHomeViewModel>(
                    factory = VmFactory { GrammarHomeViewModel(app, app.repository, app.grammarRepository, folderId) }
                )
                GrammarHomeScreen(
                    vm = vm,
                    showBack = folderId != FixedAreas.GRAMMAR_FOLDER,
                    onBack = { nav.popBackStack() },
                    onOpenMode = { mode -> nav.navigate(Routes.grammarMode(folderId, mode)) }
                )
            }
            composable(
                route = Routes.GRAMMAR_MODE,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType }, navArgument("mode") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val mode = e.arguments?.getString("mode").orEmpty()
                val vm = viewModel<GrammarHomeViewModel>(
                    factory = VmFactory { GrammarHomeViewModel(app, app.repository, app.grammarRepository, folderId) }
                )
                GrammarModeScreen(
                    vm = vm, modeKey = mode, onBack = { nav.popBackStack() },
                    onMaterial = { nav.navigate(Routes.grammarMaterial(folderId, mode)) },
                    onSets = { nav.navigate(Routes.grammarSets(folderId, mode)) },
                    onPractice = { nav.navigate(Routes.grammarPractice(folderId, mode)) }
                )
            }
            composable(
                route = Routes.GRAMMAR_MATERIAL,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType }, navArgument("mode") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val mode = e.arguments?.getString("mode").orEmpty()
                val vm = viewModel<GrammarMaterialViewModel>(
                    factory = VmFactory { GrammarMaterialViewModel(app, app.grammarRepository, folderId, mode) }
                )
                GrammarMaterialScreen(
                    vm = vm, modeKey = mode, onBack = { nav.popBackStack() },
                    onEditText = { id -> nav.navigate(Routes.rich(RichTarget.GRAMMAR, id, folderId, mode)) }
                )
            }
            composable(
                route = Routes.GRAMMAR_SETS,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType }, navArgument("mode") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val mode = e.arguments?.getString("mode").orEmpty()
                val vm = viewModel<GrammarSetsViewModel>(factory = VmFactory { GrammarSetsViewModel(app.grammarRepository, folderId, mode) })
                GrammarSetsScreen(vm = vm, modeKey = mode, onBack = { nav.popBackStack() }, onOpenSet = { id -> nav.navigate(Routes.grammarQuestions(id)) })
            }
            composable(
                route = Routes.GRAMMAR_QUESTIONS,
                arguments = listOf(navArgument("setId") { type = NavType.StringType })
            ) { e ->
                val setId = e.arguments?.getString("setId").orEmpty()
                val vm = viewModel<GrammarQuestionsViewModel>(factory = VmFactory { GrammarQuestionsViewModel(app.grammarRepository, setId) })
                GrammarQuestionsScreen(vm = vm, onBack = { nav.popBackStack() }, onEdit = { id -> nav.navigate(Routes.grammarEdit(setId, id)) })
            }
            composable(
                route = Routes.GRAMMAR_EDIT,
                arguments = listOf(
                    navArgument("setId") { type = NavType.StringType },
                    navArgument("questionId") { type = NavType.StringType; nullable = true; defaultValue = null }
                )
            ) { e ->
                val setId = e.arguments?.getString("setId").orEmpty()
                val questionId = e.arguments?.getString("questionId")
                val vm = viewModel<GrammarEditViewModel>(factory = VmFactory { GrammarEditViewModel(app.grammarRepository, setId, questionId) })
                GrammarEditScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(
                route = Routes.GRAMMAR_PRACTICE,
                arguments = listOf(navArgument("folderId") { type = NavType.StringType }, navArgument("mode") { type = NavType.StringType })
            ) { e ->
                val folderId = e.arguments?.getString("folderId").orEmpty()
                val mode = e.arguments?.getString("mode").orEmpty()
                val vm = viewModel<GrammarPracticeSetupViewModel>(
                    factory = VmFactory { GrammarPracticeSetupViewModel(app.grammarRepository, folderId, mode) }
                )
                GrammarPracticeSetupScreen(
                    vm = vm, modeKey = mode, onBack = { nav.popBackStack() },
                    onPlaySet = { setId, retry -> nav.navigate(Routes.grammarPlay(folderId, mode, setId, 0, 0, 0, retry)) },
                    onPlayMixed = { easy, medium, hard, retry -> nav.navigate(Routes.grammarPlay(folderId, mode, null, easy, medium, hard, retry)) }
                )
            }
            composable(
                route = Routes.GRAMMAR_PLAY,
                arguments = listOf(
                    navArgument("folderId") { type = NavType.StringType },
                    navArgument("mode") { type = NavType.StringType },
                    navArgument("setId") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("easy") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("medium") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("hard") { type = NavType.IntType; defaultValue = 0 },
                    navArgument("retry") { type = NavType.BoolType; defaultValue = false }
                )
            ) { e ->
                val args = e.arguments
                val vm = viewModel<GrammarPlayViewModel>(
                    factory = VmFactory {
                        GrammarPlayViewModel(
                            app.grammarRepository, args?.getString("folderId").orEmpty(), args?.getString("mode").orEmpty(),
                            args?.getString("setId"), args?.getInt("easy") ?: 0, args?.getInt("medium") ?: 0,
                            args?.getInt("hard") ?: 0, args?.getBoolean("retry") ?: false
                        )
                    }
                )
                GrammarPlayScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable(Routes.HELP) { HelpScreen(onBack = { nav.popBackStack() }) }
        }
    }
}
