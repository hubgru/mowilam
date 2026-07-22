package pl.rodzinnyinbox.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import pl.rodzinnyinbox.App
import pl.rodzinnyinbox.ui.addtask.AddTaskScreen
import pl.rodzinnyinbox.ui.addtask.AddTaskViewModel
import pl.rodzinnyinbox.ui.confirm.ConfirmTasksViewModel
import pl.rodzinnyinbox.ui.ingest.IngestScreen
import pl.rodzinnyinbox.ui.settings.SettingsScreen
import pl.rodzinnyinbox.ui.settings.SettingsViewModel
import pl.rodzinnyinbox.ui.taskdetail.TaskDetailScreen
import pl.rodzinnyinbox.ui.taskdetail.TaskDetailViewModel
import pl.rodzinnyinbox.ui.tasks.TaskListScreen
import pl.rodzinnyinbox.ui.tasks.TaskListViewModel
import pl.rodzinnyinbox.ui.theme.RodzinnyInboxTheme
import pl.rodzinnyinbox.ui.voice.VoiceScreen
import pl.rodzinnyinbox.ui.voice.VoiceViewModel

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* granted or not — user can fix in settings */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }

        val app = applicationContext as App

        setContent {
            RodzinnyInboxTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val navController = rememberNavController()

                    NavHost(navController = navController, startDestination = "tasks") {

                        composable("tasks") {
                            val vm: TaskListViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    TaskListViewModel(
                                        app.container.taskRepository,
                                        app.container.categoryRepository,
                                        app.container.reminderScheduler,
                                        app.applicationContext,
                                    ) as T
                            })
                            TaskListScreen(
                                viewModel = vm,
                                onAddTask = { navController.navigate("add_task") },
                                onEditTask = { id -> navController.navigate("edit_task/$id") },
                                onTaskClick = { id -> navController.navigate("task_detail/$id") },
                                onIngest = { navController.navigate("ingest") },
                                onVoice = { navController.navigate("voice") },
                                onSettings = { navController.navigate("settings") },
                            )
                        }

                        composable("add_task") {
                            val vm: AddTaskViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    AddTaskViewModel(
                                        app,
                                        app.container.taskRepository,
                                        app.container.categoryRepository,
                                        app.container.reminderScheduler,
                                        it.savedStateHandle,
                                    ) as T
                            })
                            AddTaskScreen(
                                viewModel = vm,
                                isEdit = false,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = "edit_task/{taskId}",
                            arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                        ) { backStack ->
                            val taskId = backStack.arguments?.getString("taskId")
                            val vm: AddTaskViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    AddTaskViewModel(
                                        app,
                                        app.container.taskRepository,
                                        app.container.categoryRepository,
                                        app.container.reminderScheduler,
                                        backStack.savedStateHandle.apply { set("taskId", taskId) },
                                    ) as T
                            })
                            AddTaskScreen(
                                viewModel = vm,
                                isEdit = true,
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable(
                            route = "task_detail/{taskId}",
                            arguments = listOf(navArgument("taskId") { type = NavType.StringType }),
                        ) { backStack ->
                            val taskId = backStack.arguments?.getString("taskId")
                            val vm: TaskDetailViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    TaskDetailViewModel(
                                        app.container.taskRepository,
                                        app.container.reminderScheduler,
                                        backStack.savedStateHandle.apply { set("taskId", taskId) },
                                    ) as T
                            })
                            TaskDetailScreen(
                                viewModel = vm,
                                onEdit = { id -> navController.navigate("edit_task/$id") },
                                onBack = { navController.popBackStack() },
                            )
                        }

                        composable("ingest") {
                            val vm: ConfirmTasksViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    ConfirmTasksViewModel(
                                        pipeline = app.container.ingestionPipeline,
                                        ocrProcessor = app.container.ocrProcessor,
                                        taskRepository = app.container.taskRepository,
                                        categoryRepository = app.container.categoryRepository,
                                        reminderScheduler = app.container.reminderScheduler,
                                    ) as T
                            })
                            IngestScreen(
                                viewModel = vm,
                                onDone = { navController.popBackStack() },
                                onCancel = { navController.popBackStack() },
                            )
                        }

                        composable("voice") {
                            val voiceVm: VoiceViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    VoiceViewModel(app) as T
                            })
                            val confirmVm: ConfirmTasksViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    ConfirmTasksViewModel(
                                        pipeline = app.container.ingestionPipeline,
                                        ocrProcessor = app.container.ocrProcessor,
                                        taskRepository = app.container.taskRepository,
                                        categoryRepository = app.container.categoryRepository,
                                        reminderScheduler = app.container.reminderScheduler,
                                    ) as T
                            })
                            VoiceScreen(
                                voiceVm = voiceVm,
                                confirmVm = confirmVm,
                                onDone = { navController.popBackStack() },
                                onCancel = { navController.popBackStack() },
                            )
                        }

                        composable("settings") {
                            val vm: SettingsViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                                @Suppress("UNCHECKED_CAST")
                                override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                    SettingsViewModel(app) as T
                            })
                            SettingsScreen(
                                viewModel = vm,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}
