package com.geraldofieg.meuplayertv.ui

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.debug.AppLog

/** Mostra o log do app na tela, do mais novo para o mais antigo, para tirar foto e enviar. */
class LogActivity : AppCompatActivity() {
    private var onlyProblems = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_log)
        findViewById<TextView>(R.id.logPath).text = "Arquivo no aparelho: ${AppLog.path()}"
        findViewById<Button>(R.id.logToggle).setOnClickListener {
            onlyProblems = !onlyProblems
            render()
        }
        findViewById<Button>(R.id.logRefresh).setOnClickListener { render() }
        findViewById<Button>(R.id.logClear).setOnClickListener {
            AppLog.clear()
            render()
        }
        render()
    }

    private fun render() {
        findViewById<Button>(R.id.logToggle).text = if (onlyProblems) "Ver tudo" else "Ver só problemas"
        val lines = AppLog.readAll().lines().filter { it.isNotBlank() }
        val shown = if (onlyProblems) {
            lines.filter { it.contains(" W/") || it.contains(" E/") }.takeLast(40)
        } else {
            lines.takeLast(120)
        }.reversed()
        findViewById<TextView>(R.id.logText).text =
            if (shown.isEmpty()) "Nenhum problema registrado até agora." else shown.joinToString("\n\n")
        findViewById<android.view.View>(R.id.logScroll).scrollTo(0, 0)
    }
}
