package uz.burkozel.pro.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import uz.burkozel.engine.Grader
import uz.burkozel.engine.QType
import uz.burkozel.pro.Curriculum
import uz.burkozel.pro.R
import uz.burkozel.games.Kind
import uz.burkozel.pro.ui.parts.Pic
import uz.burkozel.pro.ui.play.PlayViewModel
import androidx.compose.foundation.layout.Box
import uz.burkozel.pro.data.GameRecord
import uz.burkozel.pro.data.OnlineGame
import uz.burkozel.pro.data.SkillStat
import uz.burkozel.pro.ui.LocalApp
import uz.burkozel.pro.ui.look.GoatPicture
import uz.burkozel.pro.ui.look.Words
import uz.burkozel.pro.ui.look.look
import uz.burkozel.pro.ui.parts.Divider
import uz.burkozel.pro.ui.parts.Head
import uz.burkozel.pro.ui.parts.Meter
import uz.burkozel.pro.ui.parts.Slip
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun skillName(t: QType): String = stringResource(
    when (t) {
        QType.POINTS_OF_SET -> R.string.skill_points_of_set
        QType.BEATS -> R.string.skill_beats
        QType.MY_POINTS -> R.string.skill_my_points
        QType.OPP_POINTS -> R.string.skill_opp_points
        QType.UNSEEN_HIGH -> R.string.skill_unseen_high
        QType.TRUMPS_UNSEEN -> R.string.skill_trumps_unseen
        QType.HIDDEN_POINTS -> R.string.skill_hidden_points
        QType.MAX_BURIED -> R.string.skill_max_buried
        QType.NEED_POINTS -> R.string.skill_need_points
        QType.TRUMP_STAY -> R.string.skill_trump_stay
        QType.OPP_TRUMP_PROB -> R.string.skill_opp_trump_prob
        QType.LEAD_BEAT_PROB -> R.string.skill_lead_beat_prob
        QType.BEST_MOVE -> R.string.skill_best_move
        QType.HIDDEN_RECEIVER -> R.string.skill_hidden_receiver
    }
)

/** Games with one friend. */
private class Rival(val name: String, val mine: Int, val his: Int)

/** Results of the games and how well each skill is known. */
@Composable
fun ResultsTab(modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val l = look
    val skills by app.repo.skills.collectAsStateWithLifecycle(initialValue = emptyList<SkillStat>())
    val games by app.repo.recentGames.collectAsStateWithLifecycle(initialValue = emptyList<GameRecord>())
    val online by app.repo.online.collectAsStateWithLifecycle(initialValue = emptyList<OnlineGame>())
    val byName = skills.associateBy { it.skill }
    val rivals = online.groupBy { it.friend }.map { (n, g) -> Rival(n, g.count { it.won }, g.count { !it.won }) }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item("title") { Text(stringResource(R.string.results_title), Modifier.heightIn(min = 60.dp).padding(top = 14.dp), l.anorText, style = Words.hero) }
        item("friends") {
            Slip {
                Head(stringResource(R.string.results_friends))
                if (rivals.isEmpty()) Text(stringResource(R.string.no_friends), Modifier.padding(top = 6.dp), l.inkSoft)
                rivals.forEachIndexed { i, r ->
                    if (i > 0) Divider()
                    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(r.name, Modifier.weight(1f), l.ink, style = Words.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(stringResource(R.string.versus, r.mine, r.his), color = l.pen, style = Words.pen.copy(fontSize = Words.hero.fontSize))
                    }
                }
            }
        }
        item("bots") {
            Slip {
                Head(stringResource(R.string.results_bots))
                if (games.isEmpty()) Text(stringResource(R.string.no_games), Modifier.padding(top = 6.dp), l.inkSoft)
                games.take(10).forEachIndexed { i, g ->
                    if (i > 0) Divider()
                    GameRow(g)
                }
            }
        }
        item("skills") {
            Column(Modifier.padding(top = 6.dp)) {
                Head(stringResource(R.string.skills_title))
                Text(stringResource(R.string.skills_hint), color = l.inkSoft, style = Words.small)
            }
        }
        items(QType.entries, key = { it.name }) { t ->
            val s = byName[t.name]
            val score = if (s == null) 0 else Grader.skillScore(s.correct, s.total)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(skillName(t), Modifier.weight(1f), l.ink, style = Words.body)
                    Text(if (s == null) stringResource(R.string.dash) else stringResource(R.string.of_count, s.correct, s.total), color = l.inkSoft, style = Words.strong)
                }
                Meter(score / 100f, color = if (score >= 75) l.good else l.anor)
            }
        }
    }
}

@Composable
private fun GameRow(g: GameRecord) {
    val l = look
    val other = Kind.entries.firstOrNull { PlayViewModel.GAME + it.name == g.stepId }
    val what = if (other != null) stringResource(gameName(other)) else if (g.stepId == "free") stringResource(R.string.free_title) else Curriculum.step(g.stepId)?.let { stringResource(it.title) } ?: g.stepId
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (other != null) Box(Modifier.size(46.dp, 37.dp), contentAlignment = Alignment.Center) { Pic(if (g.passed) R.drawable.ic_star else R.drawable.ic_cards, 26.dp, if (g.passed) l.saffron else l.inkSoft) }
        else GoatPicture(g.myPenalty.coerceAtMost(12), l.pen, Modifier.size(46.dp, 37.dp), l.line, stroke = 6.5f)
        Column(Modifier.weight(1f)) {
            Text(what, color = l.ink, style = Words.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                SimpleDateFormat("dd.MM HH:mm", Locale.US).format(Date(g.time)) + " · " + stringResource(R.string.game_line, g.mistakes), color = l.inkSoft, style = Words.small,
            )
        }
        Text(stringResource(R.string.versus, g.myPenalty, g.oppPenalty), color = l.ink, style = Words.head)
    }
}
