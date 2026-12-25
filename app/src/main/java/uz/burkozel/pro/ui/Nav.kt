package uz.burkozel.pro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import uz.burkozel.pro.AppContainer
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.R
import uz.burkozel.pro.Step
import uz.burkozel.pro.StepKind
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.ui.drill.DrillScreen
import uz.burkozel.pro.ui.drill.DrillViewModel
import uz.burkozel.pro.ui.game.GameScreen
import uz.burkozel.pro.ui.game.GameViewModel

object Routes {
    const val HOME = "home"
    const val LESSON = "lesson/{id}"
    const val DRILL = "drill/{id}"
    const val GAME = "game/{id}"
    const val DAILY = "daily"
    const val FREE = "free"
    const val STATS = "stats"
    const val RULES = "rules"
    const val SETTINGS = "settings"

    fun forStep(s: Step): String = when (s.kind) {
        StepKind.LESSON -> "lesson/${s.id}"
        StepKind.DRILL -> "drill/${s.id}"
        StepKind.GAME -> "game/${s.id}"
    }
}

@Composable
fun stepTitle(s: Step): String = stringResource(R.string.step_title_fmt, s.id, stringResource(s.title))

@Composable
private fun Loading() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
}

@Composable
private fun GoBack(nav: NavHostController) {
    LaunchedEffect(Unit) { nav.popBackStack() }
}

@Composable
fun AppNav(container: AppContainer) {
    val nav = rememberNavController()
    val repo = container.repo
    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(repo, onOpen = { nav.navigate(it) })
        }
        composable(Routes.LESSON) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            if (step == null || step.kind != StepKind.LESSON) {
                GoBack(nav)
            } else {
                LessonScreen(step, repo, onBack = { nav.popBackStack() })
            }
        }
        composable(Routes.DRILL) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.drill
            if (step == null || spec == null) {
                GoBack(nav)
            } else {
                val vm: DrillViewModel = viewModel(factory = viewModelFactory { initializer { DrillViewModel(repo, step.id, spec) } })
                DrillScreen(vm, stepTitle(step), onBack = { nav.popBackStack() })
            }
        }
        composable(Routes.GAME) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.game
            if (step == null || spec == null) {
                GoBack(nav)
            } else {
                val vm: GameViewModel = viewModel(factory = viewModelFactory { initializer { GameViewModel(repo, step.id, spec) } })
                GameScreen(vm, stepTitle(step), onBack = { nav.popBackStack() })
            }
        }
        composable(Routes.DAILY) {
            val vm: DrillViewModel = viewModel(factory = viewModelFactory { initializer { DrillViewModel(repo, null, null) } })
            DrillScreen(vm, stringResource(R.string.daily_title), onBack = { nav.popBackStack() })
        }
        composable(Routes.FREE) {
            val settings by repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
            val s = settings
            if (s == null) {
                Loading()
            } else {
                val spec = Curriculum.freeGame(s)
                val vm: GameViewModel = viewModel(factory = viewModelFactory { initializer { GameViewModel(repo, null, spec) } })
                GameScreen(vm, stringResource(R.string.free_title), onBack = { nav.popBackStack() })
            }
        }
        composable(Routes.STATS) { StatsScreen(repo, onBack = { nav.popBackStack() }) }
        composable(Routes.RULES) { RulesScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.SETTINGS) { SettingsScreen(repo, onBack = { nav.popBackStack() }) }
    }
}
