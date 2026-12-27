package com.geraldofieg.meuplayertv.ui

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.view.KeyEvent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

/**
 * Senha de 4 números para os grupos de adultos, só na TV (no celular não tem bloqueio).
 * Cada aparelho guarda a própria senha; ela não é sincronizada nem vem no app.
 */
object ParentalLock {
    /** Liberado enquanto a pessoa está no grupo protegido. */
    var unlocked = false
    /** O app saiu da tela com o grupo liberado: as telas abertas por cima da lista devem fechar. */
    var relocked = false

    fun isAdult(group: String): Boolean = group.contains("adultos", ignoreCase = true)

    fun lock() {
        unlocked = false
    }

    private fun prefs(context: Context) = context.getSharedPreferences("parental", Context.MODE_PRIVATE)

    private fun saved(context: Context): String? = prefs(context).getString("pin", null)

    /** Pede a senha (ou cria, na primeira vez) e libera o grupo. */
    fun unlock(activity: Activity, onUnlocked: () -> Unit) {
        val pin = saved(activity) ?: return create(activity) {
            unlocked = true
            onUnlocked()
        }
        ask(activity, "Digite a senha") { typed ->
            if (typed == pin) {
                unlocked = true
                onUnlocked()
            } else {
                Toast.makeText(activity, "Senha incorreta.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Opção do menu: criar a senha ou trocar (pedindo a atual). */
    fun change(activity: Activity) {
        val pin = saved(activity) ?: return create(activity) {}
        ask(activity, "Digite a senha atual") { typed ->
            if (typed == pin) create(activity) {}
            else Toast.makeText(activity, "Senha incorreta.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun create(activity: Activity, onSaved: () -> Unit) {
        ask(activity, "Crie uma senha de 4 números") { first ->
            ask(activity, "Repita a senha") { second ->
                if (first == second) {
                    prefs(activity).edit().putString("pin", first).apply()
                    Toast.makeText(activity, "Senha salva neste aparelho.", Toast.LENGTH_SHORT).show()
                    onSaved()
                } else {
                    Toast.makeText(activity, "As senhas não são iguais. Tente de novo.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    /** Teclado numérico na tela: funciona com as setas do controle. */
    private fun ask(activity: Activity, title: String, onPin: (String) -> Unit) {
        var typed = ""
        val dots = TextView(activity).apply {
            textSize = 32f
            gravity = Gravity.CENTER
        }
        fun paint() {
            dots.text = (0 until 4).joinToString("  ") { if (it < typed.length) "●" else "○" }
        }
        paint()
        val box = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 20)
            addView(dots)
        }
        val dialog = AlertDialog.Builder(activity).setTitle(title).setView(box).create()
        fun press(key: String) {
            when (key) {
                "Apagar" -> typed = typed.dropLast(1)
                "Cancelar" -> dialog.dismiss()
                else -> if (typed.length < 4) typed += key
            }
            paint()
            if (typed.length == 4) {
                dialog.dismiss()
                onPin(typed)
            }
        }
        var first: Button? = null
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "Apagar", "0", "Cancelar").chunked(3).forEach { keys ->
            val row = LinearLayout(activity)
            keys.forEach { key ->
                val button = Button(activity).apply {
                    text = key
                    setOnClickListener { press(key) }
                }
                if (first == null) first = button
                row.addView(button, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            }
            box.addView(row)
        }
        // Controles com números digitam direto.
        dialog.setOnKeyListener { _, code, event ->
            if (code in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
                if (event.action == KeyEvent.ACTION_DOWN) press((code - KeyEvent.KEYCODE_0).toString())
                true
            } else {
                false
            }
        }
        dialog.show()
        dialog.window?.setLayout((activity.resources.displayMetrics.widthPixels * 0.4f).toInt(), LinearLayout.LayoutParams.WRAP_CONTENT)
        first?.requestFocus()
    }
}
