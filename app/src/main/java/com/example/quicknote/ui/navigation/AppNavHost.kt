package com.example.quicknote.ui.navigation

import androidx.compose.runtime.Composable
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.quicknote.ui.editor.NoteEditorScreen
import com.example.quicknote.ui.editor.NoteEditorViewModel
import com.example.quicknote.ui.notes.NotesListScreen
import com.example.quicknote.ui.notes.NotesListViewModel

object Routes {
    const val NOTES = "notes"
    const val EDITOR = "editor/{noteId}?startVoice={startVoice}"

    fun editor(noteId: Long = 0L, startVoice: Boolean = false): String =
        "editor/$noteId?startVoice=$startVoice"
}

@Composable
fun AppNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.NOTES
    ) {
        composable(Routes.NOTES) {
            val viewModel: NotesListViewModel = hiltViewModel()
            NotesListScreen(
                viewModel = viewModel,
                onOpenNote = { noteId, startVoice ->
                    navController.navigate(Routes.editor(noteId, startVoice))
                }
            )
        }

        composable(
            route = Routes.EDITOR,
            arguments = listOf(
                navArgument("noteId") {
                    type = NavType.LongType
                    defaultValue = 0L
                },
                navArgument("startVoice") {
                    type = NavType.BoolType
                    defaultValue = false
                }
            )
        ) { backStackEntry ->
            val startVoice = backStackEntry.arguments?.getBoolean("startVoice") ?: false
            val viewModel: NoteEditorViewModel = hiltViewModel()
            NoteEditorScreen(
                viewModel = viewModel,
                startVoiceOnLaunch = startVoice,
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
