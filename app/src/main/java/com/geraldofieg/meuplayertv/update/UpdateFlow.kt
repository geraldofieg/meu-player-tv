package com.geraldofieg.meuplayertv.update

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.geraldofieg.meuplayertv.debug.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Conversa com o usuário sobre a atualização: pergunta, baixa e abre o instalador do Android.
 * Favoritos, login e posição dos filmes ficam guardados, porque a versão nova entra por cima.
 */
class UpdateFlow(private val activity: AppCompatActivity) {
    private var lastCheck = 0L
    private var declinedCode = -1
    private var checking = false
    private var dialog: AlertDialog? = null
    /** Versão que esperava a permissão de instalar; ao voltar das configurações, continua sozinho. */
    private var waitingPermission: RemoteVersion? = null

    /** Chamado sempre que a tela principal volta a aparecer. */
    fun onResume() {
        waitingPermission?.let { version ->
            if (canInstall()) {
                waitingPermission = null
                download(version)
                return
            }
        }
        val now = System.currentTimeMillis()
        if (lastCheck == 0L || now - lastCheck >= AppUpdate.CHECK_INTERVAL_MS) check(manual = false)
    }

    fun check(manual: Boolean) {
        if (checking || dialog?.isShowing == true) return
        checking = true
        lastCheck = System.currentTimeMillis()
        val installed = AppUpdate.installedCode(activity)
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { AppUpdate.fetchRemote() } }
            checking = false
            result.onFailure {
                AppLog.w("ATUALIZA", "não foi possível checar versão nova: ${it.message}")
                if (manual) toast("Não foi possível procurar atualização agora. Confira a internet.")
            }
            result.onSuccess { remote ->
                AppLog.i("ATUALIZA", "instalada ${AppUpdate.installedName(activity)} ($installed), publicada ${remote.name} (${remote.code})")
                when {
                    remote.code <= installed -> if (manual) toast("Você já está na versão mais nova (${AppUpdate.installedName(activity)}).")
                    !manual && remote.code == declinedCode -> Unit
                    else -> ask(remote)
                }
            }
        }
    }

    private fun ask(remote: RemoteVersion) {
        if (activity.isFinishing) return
        dialog = AlertDialog.Builder(activity)
            .setTitle("Versão nova disponível")
            .setMessage(
                "Versão instalada: ${AppUpdate.installedName(activity)}\nVersão nova: ${remote.name}\n\n" +
                    "Seus favoritos, login e a posição dos filmes continuam guardados.",
            )
            .setPositiveButton("Atualizar agora") { _, _ -> start(remote) }
            .setNegativeButton("Depois") { _, _ ->
                declinedCode = remote.code
                AppLog.i("ATUALIZA", "usuário deixou para depois")
            }
            .create()
        dialog?.show()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
    }

    private fun start(remote: RemoteVersion) {
        if (canInstall()) {
            download(remote)
            return
        }
        AppLog.i("ATUALIZA", "falta liberar a instalação de apps para o Meu Player TV")
        dialog = AlertDialog.Builder(activity)
            .setTitle("Liberar atualização (só na primeira vez)")
            .setMessage(
                "O Fire TV precisa permitir que o Meu Player TV instale a versão nova.\n\n" +
                    "Na próxima tela, ative a opção do Meu Player TV e aperte Voltar. A atualização continua sozinha.\n\n" +
                    "Se a tela não abrir, vá em Configurações → Minha Fire TV → Opções do desenvolvedor → " +
                    "Instalar apps desconhecidos → Meu Player TV.",
            )
            .setPositiveButton("Abrir configuração") { _, _ ->
                waitingPermission = remote
                openPermissionScreen()
            }
            .setNegativeButton("Agora não", null)
            .create()
        dialog?.show()
        dialog?.getButton(AlertDialog.BUTTON_POSITIVE)?.requestFocus()
    }

    private fun download(remote: RemoteVersion) {
        val progress = AlertDialog.Builder(activity)
            .setTitle("Baixando versão ${remote.name}")
            .setMessage("Começando…")
            .setCancelable(false)
            .create()
        dialog = progress
        progress.show()
        AppLog.i("ATUALIZA", "baixando versão ${remote.name}")
        activity.lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    AppUpdate.download(activity, remote.apkUrl) { percent ->
                        activity.runOnUiThread {
                            progress.setMessage(if (percent >= 0) "$percent%" else "Baixando…")
                        }
                    }
                }
            }
            progress.dismiss()
            result.onSuccess { install(it) }
            result.onFailure {
                AppLog.w("ATUALIZA", "download falhou: ${it.message}")
                toast("Não foi possível baixar a versão nova. Tente de novo mais tarde.")
            }
        }
    }

    private fun install(file: File) {
        val uri = if (Build.VERSION.SDK_INT >= 24) {
            FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
        } else {
            Uri.fromFile(file)
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            AppLog.i("ATUALIZA", "abrindo o instalador do Android")
            activity.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            AppLog.e("ATUALIZA", "instalador do Android não abriu: ${e.message}")
            toast("O instalador não abriu. Atualize pelo Downloader com o mesmo código de sempre.")
        }
    }

    private fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < 26 || activity.packageManager.canRequestPackageInstalls()

    private fun openPermissionScreen() {
        val specific = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}"))
        val attempts = listOf(specific, Intent(Settings.ACTION_SECURITY_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        for (intent in attempts) {
            try {
                activity.startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                continue
            } catch (e: SecurityException) {
                continue
            }
        }
        toast("Abra as Configurações do Fire TV pelo controle e libere o Meu Player TV.")
    }

    private fun toast(text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
