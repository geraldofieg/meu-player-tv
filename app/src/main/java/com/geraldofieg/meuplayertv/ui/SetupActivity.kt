package com.geraldofieg.meuplayertv.ui

import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.geraldofieg.meuplayertv.R
import com.geraldofieg.meuplayertv.data.SecureProfileStore
import com.geraldofieg.meuplayertv.model.Profile
import com.geraldofieg.meuplayertv.model.SourceType
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

class SetupActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_setup)

        val store = SecureProfileStore(this)
        val name = findViewById<EditText>(R.id.profileName)
        val typeGroup = findViewById<RadioGroup>(R.id.sourceType)
        val typeM3u = findViewById<RadioButton>(R.id.typeM3u)
        val typeXtream = findViewById<RadioButton>(R.id.typeXtream)
        val m3uFields = findViewById<LinearLayout>(R.id.m3uFields)
        val xtreamFields = findViewById<LinearLayout>(R.id.xtreamFields)
        val m3uUrl = findViewById<EditText>(R.id.m3uUrl)
        val serverUrl = findViewById<EditText>(R.id.serverUrl)
        val username = findViewById<EditText>(R.id.username)
        val password = findViewById<EditText>(R.id.password)
        val error = findViewById<TextView>(R.id.setupError)
        val save = findViewById<Button>(R.id.saveButton)

        fun updateFields() {
            val isM3u = typeM3u.isChecked
            m3uFields.visibility = if (isM3u) View.VISIBLE else View.GONE
            xtreamFields.visibility = if (isM3u) View.GONE else View.VISIBLE
            // Ao escolher Xtream com o servidor em branco, já vem o endereço usado neste app. Dá para editar.
            if (!isM3u && serverUrl.text.isNullOrBlank()) serverUrl.setText(DEFAULT_XTREAM_SERVER)
        }

        store.load()?.let { profile ->
            name.setText(profile.name)
            m3uUrl.setText(profile.m3uUrl)
            serverUrl.setText(profile.serverUrl)
            username.setText(profile.username)
            password.setText(profile.password)
            if (profile.type == SourceType.XTREAM) typeXtream.isChecked = true else typeM3u.isChecked = true
        }
        updateFields()
        typeGroup.setOnCheckedChangeListener { _, _ -> updateFields() }

        save.setOnClickListener {
            error.visibility = View.GONE
            val type = if (typeM3u.isChecked) SourceType.M3U else SourceType.XTREAM
            val profile = Profile(
                name = name.text.toString().trim().ifBlank { "Minha TV" },
                type = type,
                m3uUrl = m3uUrl.text.toString().trim(),
                serverUrl = serverUrl.text.toString().trim().trimEnd('/'),
                username = username.text.toString().trim(),
                password = password.text.toString(),
            )
            val validationError = validate(profile)
            if (validationError != null) {
                error.text = validationError
                error.visibility = View.VISIBLE
                return@setOnClickListener
            }
            runCatching { store.save(profile) }
                .onSuccess { finish() }
                .onFailure {
                    error.text = "Não foi possível proteger e salvar os dados neste aparelho."
                    error.visibility = View.VISIBLE
                }
        }
    }

    companion object {
        /** Só o endereço do servidor. Usuário e senha nunca ficam no código. */
        const val DEFAULT_XTREAM_SERVER = "http://livebr.in"
    }

    private fun validate(profile: Profile): String? {
        val url = if (profile.type == SourceType.M3U) profile.m3uUrl else profile.serverUrl
        val parsed = url.toHttpUrlOrNull()
        if (parsed == null || (parsed.scheme != "http" && parsed.scheme != "https")) {
            return "Informe um endereço completo começando com http:// ou https://."
        }
        if (profile.type == SourceType.XTREAM && profile.username.isBlank()) return "Informe o usuário."
        if (profile.type == SourceType.XTREAM && profile.password.isBlank()) return "Informe a senha."
        return null
    }
}
