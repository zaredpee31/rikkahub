package me.rerere.rikkahub.data.ai.tools

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.companion.HomeLink
import me.rerere.workspace.WorkspaceManager
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import org.json.JSONObject
import org.koin.java.KoinJavaComponent.getKoin

private val uploadClient by lazy {
    OkHttpClient.Builder().followRedirects(false).retryOnConnectionFailure(false)
        .writeTimeout(60, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.MINUTES).build()
}
private fun uploadError(reason: String) = buildJsonObject {
    put("success", false); put("error", reason)
}.toString()

internal fun workspaceUploadTool(root: String, approval: Boolean) = Tool(
    name = "workspace_upload",
    description = "Privately upload one ordinary file under /workspace/ to the home server. Binary, verified, no overwrite. Not publication. Retry by calling again after checking errors.",
    parameters = { InputSchema.Obj(properties = buildJsonObject {
        for ((field, hint) in mapOf("path" to "Absolute /workspace/ file path", "target" to "Preset: inbox (default), xhs, assets", "filename" to "Optional single filename, defaults to original")) {
            put(field,buildJsonObject { put("type","string"); put("description",hint) })
        }
    }, required = listOf("path")) },
    needsApproval = { approval },
    execute = { args ->
        val result = withContext(Dispatchers.IO) {
            try {
                val a = args.jsonObject
                uploadPrivate(root,a["path"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    a["target"]?.jsonPrimitive?.contentOrNull ?: "inbox",a["filename"]?.jsonPrimitive?.contentOrNull)
            } catch (e: CancellationException) { throw e }
            catch (e: android.system.ErrnoException) { uploadError("文件无法打开或路径不安全，errno=${e.errno}") }
            catch (e: java.io.InterruptedIOException) { uploadError("上传超时，请核对目标后重试") }
            catch (e: IOException) { uploadError("传输或读取失败（${e.javaClass.simpleName}），请核对目标后重试") }
            catch (e: Exception) { uploadError("上传失败：${e.javaClass.simpleName}") }
        }
        listOf(UIMessagePart.Text(result))
    },
)

private suspend fun uploadPrivate(root: String, path: String, target: String, overrideName: String?): String {
    val segments = path.removePrefix("/workspace/").split('/')
    if (!path.startsWith("/workspace/") || segments.any { it.isEmpty() || it == "." || it == ".." || '\u0000' in it }) return uploadError("仅允许 /workspace/ 内的普通文件")
    val name = overrideName ?: segments.last()
    if (name.isBlank() || name in listOf(".","..") || name.any { it == '/' || it == '\\' || it.isISOControl() }) return uploadError("文件名无效")
    if (!target.matches(Regex("[A-Za-z0-9_-]{1,48}"))) return uploadError("目标必须是预设名")
    // Resolve Android's trusted app data prefix first (e.g. /data/user/0 vs /data/data).
    // Reject symlinks in the workspace tree, not aliases above that boundary.
    val manager = getKoin().get<WorkspaceManager>()
    val workspace = manager.workspaceDir(root).absoluteFile
    val appFiles = requireNotNull(workspace.parentFile?.parentFile).canonicalFile
    val dirs = listOf(requireNotNull(workspace.parentFile).name, workspace.name, manager.filesDir(root).name)
    var file = appFiles
    for (part in dirs + segments) {
        file = File(file,part)
        if (OsConstants.S_ISLNK(Os.lstat(file.path).st_mode)) return uploadError("不允许工作区内的符号链接")
    }
    if (file.canonicalFile != file) return uploadError("工作区文件实际路径不一致")
    if (!file.isFile) return uploadError("不是普通文件")
    val (home,auth) = try { HomeLink.connection() } catch (e: CancellationException) { throw e }
        catch (_: Exception) { return uploadError("HomeLink 未连接") }
    if (!home.startsWith("https://")) return uploadError("必须使用 HTTPS")
    val fd = Os.open(file.path, OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW or OsConstants.O_NONBLOCK, 0)
    val dup = try { ParcelFileDescriptor.dup(fd) } finally { Os.close(fd) }
    return ParcelFileDescriptor.AutoCloseInputStream(dup).use { input ->
        val info = Os.fstat(input.fd)
        if (!OsConstants.S_ISREG(info.st_mode) || info.st_nlink.toLong() != 1L) return@use uploadError("拒绝特殊文件或硬链接")
        val opened = File(Os.readlink("/proc/self/fd/${dup.fd}"))
        if (opened.canonicalFile != file || file.canonicalFile != file) return@use uploadError("文件打开后路径发生变化")
        val current = Os.lstat(file.path)
        if (current.st_dev != info.st_dev || current.st_ino != info.st_ino) return@use uploadError("文件已被替换")
        val size = info.st_size
        val digest = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(65536)
        var remaining = size
        while (remaining > 0) {
            val count = input.read(buf,0,minOf(remaining,buf.size.toLong()).toInt())
            if (count <= 0) return@use uploadError("源文件读取不完整")
            digest.update(buf,0,count); remaining -= count
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        Os.lseek(input.fd,0L,OsConstants.SEEK_SET)
        val body = object : RequestBody() {
            override fun contentType() = "application/octet-stream".toMediaType()
            override fun contentLength() = size
            override fun isOneShot() = true
            override fun writeTo(sink: BufferedSink) {
                var left = size
                while (left > 0) {
                    val count = input.read(buf,0,minOf(left,buf.size.toLong()).toInt())
                    if (count <= 0) throw java.io.EOFException()
                    sink.write(buf,0,count); left -= count
                }
            }
        }
        val req = Request.Builder().url("$home/companion/workspace/upload")
            .header("Authorization","Bearer $auth").header("X-Workspace-Target",target)
            .header("X-Workspace-Name",Uri.encode(name)).header("X-Workspace-SHA256",sha).post(body).build()
        uploadClient.newCall(req).execute().use response@{ r ->
            val obj = runCatching { JSONObject(r.peekBody(8192L).string()) }.getOrNull()
            if (!r.isSuccessful || obj == null) return@response uploadError("HTTP ${r.code}：" + when (r.code) {
                401,403 -> "鉴权失败或禁止写入"
                413 -> "超过服务器文件大小上限"
                400,408,409,422,429,507 -> obj?.optString("error") ?: "上传未完成"
                else -> "家庭服务不可用或响应异常"
            })
            if (!obj.optBoolean("success") || !obj.optBoolean("verified") || obj.optString("sha256") != sha || obj.optLong("size_bytes",-1L) != size) return@response uploadError("回执校验失败，请先核对目标")
            buildJsonObject {
                put("success",true); put("verified",true); put("size_bytes",size); put("sha256",sha)
                put("filename",obj.getString("filename")); put("server_path",obj.getString("server_path"))
            }.toString()
        }
    }
}
