package br.com.estudos.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import br.com.estudos.app.ui.AppNav
import br.com.estudos.app.ui.theme.LibTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as StudyApp
        setContent {
            LibTheme {
                AppNav(app)
            }
        }
    }
}
