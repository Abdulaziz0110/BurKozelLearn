package uz.burkozel.pro.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.StateFlow
import uz.burkozel.games.Kind
import uz.burkozel.games.Pirra
import uz.burkozel.games.Rules
import uz.burkozel.pro.AppContainer
import uz.burkozel.pro.data.GameChoice
import uz.burkozel.pro.ui.play.GymScreen
import uz.burkozel.pro.ui.play.GymViewModel
import uz.burkozel.pro.ui.play.PlayScreen
import uz.burkozel.pro.ui.play.PlaySpec
import uz.burkozel.pro.ui.play.PlayViewModel
import uz.burkozel.pro.ui.screens.GamePage
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.R
import uz.burkozel.pro.Step
import uz.burkozel.pro.StepKind
import uz.burkozel.pro.data.SettingsEntity
import uz.burkozel.pro.ui.drill.DrillScreen
import uz.burkozel.pro.ui.drill.DrillViewModel
import uz.burkozel.pro.ui.game.GameScreen
import uz.burkozel.pro.ui.game.GameViewModel
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.look.paper
import uz.burkozel.pro.ui.online.JoinScreen
import uz.burkozel.pro.ui.online.OnlineScreen
import uz.burkozel.pro.ui.parts.Line
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.screens.HomeSheetViews
import uz.burkozel.pro.ui.screens.HomeSheets
import uz.burkozel.pro.ui.screens.HomeTab
import uz.burkozel.pro.ui.screens.LearnTab
import uz.burkozel.pro.ui.screens.LessonScreen
import uz.burkozel.pro.ui.screens.NewsSheet
import uz.burkozel.pro.ui.screens.ResultsTab
import uz.burkozel.pro.ui.screens.RulesScreen
import uz.burkozel.pro.ui.screens.SettingsScreen

val LocalApp = staticCompositionLocalOf<AppContainer> { error("no container") }

private tailrec fun find(c: Context): Activity? = when (c) {
    is Activity -> c
    is ContextWrapper -> find(c.baseContext)
    else -> null
}

@Composable
fun activity(): Activity? = find(LocalContext.current)

object Routes {
    const val HOME = "home"
    const val LESSON = "lesson/{id}"
    const val DRILL = "drill/{id}"
    const val GAME = "game/{id}"
    const val DAILY = "daily"
    const val FREE = "free"
    const val GYM = "gym/{id}"
    const val PLAY_STEP = "playstep/{id}"
    const val PAGE = "page/{kind}"
    const val PLAY = "play/{kind}"
    const val RULES = "rules/{kind}"
    const val SETTINGS = "settings"
    const val JOIN = "join"
    const val ONLINE = "online"

    fun game(k: Kind) = "page/${k.name}"
    fun play(k: Kind) = "play/${k.name}"
    fun rules(k: Kind) = "rules/${k.name}"

    /** Not a page of its own: the second tab with this game. */
    fun learn(k: Kind) = "learn:${k.name}"

    fun forStep(s: Step): String = when (s.kind) {
        StepKind.LESSON -> "lesson/${s.id}"
        StepKind.DRILL -> "drill/${s.id}"
        StepKind.GAME -> "game/${s.id}"
        StepKind.GYM -> "gym/${s.id}"
        StepKind.PLAY -> "playstep/${s.id}"
    }
}

/** A game with bots as it has been chosen on the page of the game. */
private fun freePlay(k: Kind, c: GameChoice, s: SettingsEntity): PlaySpec {
    val pairs = k == Kind.PIRRA && c.table == 3
    val n = if (c.table == 3) 4 else c.table + 2
    val variant = when (k) { Kind.DURAK -> c.variant and 1; Kind.PIRRA -> c.variant and (Pirra.CLEAN or Pirra.SHORT); else -> 0 }
    return PlaySpec(Rules(k, n, pairs, variant), c.level, s.hints, s.feedback)
}

@Composable
private fun GoBack(nav: NavHostController) {
    LaunchedEffect(Unit) { nav.popBackStack() }
}

/** [toTable] becomes a new number every time a notification asks for the online table. */
@Composable
fun AppNav(app: AppContainer, toTable: StateFlow<Int>) {
    val nav = rememberNavController()
    val repo = app.repo
    val asked by toTable.collectAsStateWithLifecycle()
    LaunchedEffect(asked) { if (asked > 0 && app.hub.active) nav.navigate(Routes.ONLINE) { launchSingleTop = true; popUpTo(Routes.HOME) } }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var learn by rememberSaveable { mutableStateOf(Kind.BURKOZEL) }
    fun back() {
        if (nav.currentBackStackEntry?.destination?.route != Routes.HOME) nav.popBackStack()
    }
    NavHost(
        nav, Routes.HOME, Modifier.fillMaxSize().background(look.page),
        enterTransition = { fadeIn(tween(200)) + scaleIn(tween(240), 0.96f) }, exitTransition = { fadeOut(tween(120)) },
        popEnterTransition = { fadeIn(tween(200)) }, popExitTransition = { fadeOut(tween(160)) + scaleOut(tween(200), 0.96f) },
    ) {
        composable(Routes.HOME) { Tabs(app, tab, { tab = it }, learn, { learn = it }) { nav.navigate(it) { launchSingleTop = true } } }
        fun kind(e: androidx.navigation.NavBackStackEntry) = Kind.entries.firstOrNull { it.name == e.arguments?.getString("kind") }
        composable(Routes.PAGE) { entry ->
            val k = kind(entry)
            if (k == null) GoBack(nav) else GamePage(k, { to ->
                if (to.startsWith("learn:")) {
                    learn = k
                    tab = 1
                    nav.popBackStack(Routes.HOME, false)
                } else nav.navigate(to) { launchSingleTop = true }
            }) { back() }
        }
        composable(Routes.PLAY) { entry ->
            val k = kind(entry)
            val settings by repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
            val s = settings
            if (k == null) GoBack(nav) else if (s != null) {
                val vm: PlayViewModel = viewModel(factory = viewModelFactory { initializer { PlayViewModel(repo, app.plays, null, freePlay(k, app.prefs.now.game(k), s)) } })
                PlayScreen(vm) { back() }
            }
        }
        composable(Routes.PLAY_STEP) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.play
            if (step == null || spec == null) GoBack(nav) else {
                val vm: PlayViewModel = viewModel(factory = viewModelFactory { initializer { PlayViewModel(repo, app.plays, step.id, spec) } })
                PlayScreen(vm) { back() }
            }
        }
        composable(Routes.GYM) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.gym
            if (step == null || spec == null) GoBack(nav) else {
                val vm: GymViewModel = viewModel(factory = viewModelFactory { initializer { GymViewModel(repo, step.id, spec) } })
                GymScreen(vm, stringResource(step.title)) { back() }
            }
        }
        composable(Routes.LESSON) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            if (step == null || step.kind != StepKind.LESSON) GoBack(nav) else LessonScreen(step) { back() }
        }
        composable(Routes.DRILL) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.drill
            if (step == null || spec == null) GoBack(nav) else {
                val vm: DrillViewModel = viewModel(factory = viewModelFactory { initializer { DrillViewModel(repo, step.id, spec) } })
                DrillScreen(vm, stringResource(step.title)) { back() }
            }
        }
        composable(Routes.GAME) { entry ->
            val step = Curriculum.step(entry.arguments?.getString("id") ?: "")
            val spec = step?.game
            if (step == null || spec == null) GoBack(nav) else {
                val vm: GameViewModel = viewModel(factory = viewModelFactory { initializer { GameViewModel(repo, app.games, step.id, spec) } })
                GameScreen(vm) { back() }
            }
        }
        composable(Routes.DAILY) {
            val vm: DrillViewModel = viewModel(factory = viewModelFactory { initializer { DrillViewModel(repo, null, null) } })
            DrillScreen(vm, stringResource(R.string.daily_title)) { back() }
        }
        composable(Routes.FREE) {
            val settings by repo.settings.collectAsStateWithLifecycle<SettingsEntity?>(initialValue = null)
            val s = settings
            if (s != null) {
                val vm: GameViewModel = viewModel(factory = viewModelFactory { initializer {
                    GameViewModel(repo, app.games, null, Curriculum.freeGame(s)) { Curriculum.freeGame(s.copy(players = it.players, teams = it.teams, botLevel = it.botLevel)) }
                } })
                GameScreen(vm) { back() }
            }
        }
        composable(Routes.JOIN) {
            JoinScreen({ back() }) {
                app.hub.join(it)
                nav.navigate(Routes.ONLINE) { popUpTo(Routes.HOME) }
            }
        }
        composable(Routes.ONLINE) { OnlineScreen({ nav.popBackStack(Routes.HOME, false) }) { nav.navigate(Routes.JOIN) { popUpTo(Routes.HOME) } } }
        composable(Routes.RULES) { entry -> RulesScreen(kind(entry) ?: Kind.BURKOZEL) { back() } }
        composable(Routes.SETTINGS) { SettingsScreen { back() } }
    }
}

/** Three pages; the open one is a card drawn from a hand. */
@Composable
private fun Tabs(app: AppContainer, tab: Int, onTab: (Int) -> Unit, learn: Kind, onLearn: (Kind) -> Unit, onOpen: (String) -> Unit) {
    val l = look
    val sheets = remember { HomeSheets() }
    val news by app.news.collectAsStateWithLifecycle()
    androidx.activity.compose.BackHandler(tab != 0) { onTab(0) }
    Box(Modifier.fillMaxSize().paper(l)) {
        Column(Modifier.fillMaxSize()) {
            AnimatedContent(tab, Modifier.weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)), transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "tab") {
                when (it) {
                    0 -> HomeTab(sheets, onOpen)
                    1 -> LearnTab(learn, onLearn, onOpen)
                    else -> ResultsTab()
                }
            }
            Row(Modifier.fillMaxWidth().background(l.card).border(1.dp, l.line).navigationBarsPadding().padding(horizontal = 10.dp)) {
                Tab(R.drawable.ic_cards, stringResource(R.string.tab_game), tab == 0, Modifier.weight(1f)) { onTab(0) }
                Tab(R.drawable.ic_learn, stringResource(R.string.tab_learn), tab == 1, Modifier.weight(1f)) { onTab(1) }
                Tab(R.drawable.ic_notebook, stringResource(R.string.tab_results), tab == 2, Modifier.weight(1f)) { onTab(2) }
            }
        }
        HomeSheetViews(sheets)
        NewsSheet(news.isNotEmpty(), remember(news.isNotEmpty()) { news }, app::newsSeen)
    }
}

@Composable
private fun Tab(icon: Int, label: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val l = look
    val up by animateDpAsState(if (on) (-9).dp else 0.dp, spring(0.55f, 500f), label = "tab")
    Column(modifier.heightIn(min = 66.dp).selectable(on, remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick).padding(top = 6.dp, bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val shape = RoundedCornerShape(7.dp)
        Box(
            Modifier.offset { IntOffset(0, up.roundToPx()) }.size(32.dp, 40.dp).background(if (on) l.anor else Color.Transparent, shape).border(1.5.dp, if (on) l.anor else Color.Transparent, shape),
            contentAlignment = Alignment.Center,
        ) { Pic(icon, 23.dp, if (on) l.onAnor else l.inkSoft) }
        Line(label, Words.tiny, if (on) l.anorText else l.inkSoft)
    }
}
