package dev.jsjh.timebox.feature.root

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.jsjh.timebox.R
import dev.jsjh.timebox.data.repository.FakeDailyTaskDao
import dev.jsjh.timebox.data.repository.FakeTaskTemplateDao
import dev.jsjh.timebox.data.repository.RoomTaskRepository
import dev.jsjh.timebox.domain.model.DailyTask
import dev.jsjh.timebox.domain.model.ScheduleBlock
import dev.jsjh.timebox.feature.editor.TaskEditorDialog
import dev.jsjh.timebox.feature.editor.TaskEditorDraft
import dev.jsjh.timebox.feature.home.HomeScreen
import dev.jsjh.timebox.feature.tutorial.TutorialTargetRegistry
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StabilityRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val today = LocalDate.of(2026, 10, 25)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun saveEditorCommitsPendingTagInputAndDeduplicatesTags() = runBlocking {
        val dao = FakeDailyTaskDao()
        val repo = RoomTaskRepository(FakeTaskTemplateDao(), dao, anchorDate = today)
        val state = TimeBoxingAppState(repo, today, CoroutineScope(coroutineContext))
        withTimeout(5_000) { while (!state.selectedDateTasksLoaded) delay(1) }

        state.openNewTaskEditor(today)
        state.updateEditor {
            it.copy(
                title = "Tagged task",
                tags = listOf("work"),
                tagInput = " #focus "
            )
        }
        state.saveEditor()
        withTimeout(5_000) { while (state.editorDraft != null) delay(1) }
        withTimeout(5_000) { while (repo.getTasks(today).isEmpty()) delay(1) }

        val saved = repo.getTasks(today).single { it.title == "Tagged task" }
        assertEquals(listOf("work", "focus"), saved.tags)

        // Duplicate pending tagInput should not be appended again.
        state.openTaskEditor(saved.id, today)
        withTimeout(5_000) { while (state.editorDraft?.taskId != saved.id) delay(1) }
        state.updateEditor { it.copy(tagInput = "#work") }
        state.saveEditor()
        withTimeout(5_000) { while (state.editorDraft != null) delay(1) }
        assertEquals(listOf("work", "focus"), repo.getTask(today, saved.id)?.tags)
    }

    @Test
    fun homeScreenTutorialKeepsDemoCurrentTimeForNowCard() {
        val registry = TutorialTargetRegistry()
        val demoTask = DailyTask(
            id = "demo-now",
            date = today,
            title = "Demo 2PM Focus",
            schedule = ScheduleBlock(14 * 60, 15 * 60)
        )
        setLocalizedContent {
            HomeScreen(
                tasks = listOf(demoTask),
                date = today,
                currentTime = LocalTime.of(14, 0),
                onOpenTimetable = {},
                onMarkTaskComplete = {},
                onOpenTask = {},
                onAddTask = {},
                tutorialTargetRegistry = registry
            )
        }

        compose.onNodeWithText("Demo 2PM Focus").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.home_no_current_title)).assertDoesNotExist()
    }

    @Test
    fun editingOtherHabitShowsEditTitleAndSaveButton() {
        val draft = TaskEditorDraft(
            taskId = null,
            templateId = "tpl-habit-1",
            date = today,
            title = "Weekend review",
            recurringEnabled = true
        )
        setLocalizedContent {
            TaskEditorDialog(
                draft = draft,
                today = today,
                onChange = {},
                onDismiss = {},
                onSave = {},
                onDelete = {}
            )
        }

        compose.onNodeWithText(context.getString(R.string.editor_edit_task)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.editor_save)).assertIsDisplayed()
    }

    private fun setLocalizedContent(content: @androidx.compose.runtime.Composable () -> Unit) {
        val localized = context.createConfigurationContext(
            Configuration(context.resources.configuration).apply { setLocale(Locale.ENGLISH) }
        )
        compose.setContent {
            CompositionLocalProvider(
                LocalContext provides localized,
                LocalConfiguration provides localized.resources.configuration
            ) {
                content()
            }
        }
    }
}
