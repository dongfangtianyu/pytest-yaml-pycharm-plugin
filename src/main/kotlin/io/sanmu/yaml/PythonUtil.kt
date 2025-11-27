package io.sanmu.pytest.yaml

import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.CapturingProcessHandler
import com.intellij.openapi.diagnostic.Logger
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.project.Project
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.openapi.roots.ProjectRootManager
import com.jetbrains.python.sdk.PythonSdkUtil
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * 提供与 Python 相关的实用工具函数，例如查找 Python SDK、可执行文件以及执行 Python 命令。
 * 设计为 Kotlin 的 [object]（单例），方便在整个插件中直接调用，无需实例化。
 */
object PythonUtil : IPythonUtil {

    private val LOG = Logger.getInstance(PythonUtil::class.java)

    // Python 可执行文件的常见名称列表，用于在系统PATH中查找
    private val PYTHON_EXECUTABLE_NAMES = listOf("python", "python3")

    /**
     * 获取当前项目的 Python SDK。
     * @param project 当前项目
     * @return Python SDK 实例，如果项目未配置 Python SDK 或配置的不是 Python SDK，则返回 `null`。
     */
    override fun getPythonSdk(project: Project): Sdk? {
        // 1. 尝试获取项目级别的 SDK
        val projectSdk = ProjectRootManager.getInstance(project).projectSdk
        if (projectSdk != null && PythonSdkUtil.isPythonSdk(projectSdk)) {
            return projectSdk
        }

        // 2. 如果项目级别没有，尝试遍历所有模块，获取第一个有效的 Python SDK
        // 这在 PyCharm 中常见，或者在 IDEA 中模块单独配置了 SDK
        val modules = com.intellij.openapi.module.ModuleManager.getInstance(project).modules
        for (module in modules) {
            val moduleSdk = PythonSdkUtil.findPythonSdk(module)
            if (moduleSdk != null && PythonSdkUtil.isPythonSdk(moduleSdk)) {
                return moduleSdk
            }
        }

        return null
    }

    /**
     * 查找 Python 可执行文件的绝对路径。
     * 仅使用从项目SDK中获取的路径。不再尝试从系统环境变量 `PATH` 中查找，以避免使用了错误的系统Python环境。
     * @param sdk Python SDK 实例，可为 `null`。
     * @return Python 可执行文件的绝对路径字符串，如果找不到则返回 `null`。
     */
    override fun findPythonExecutable(sdk: Sdk?): String? {
        // 优先使用SDK中配置的Python解释器路径
        sdk?.homePath?.let { sdkHome ->
            val sdkPython = File(sdkHome)
            if (sdkPython.exists() && sdkPython.canExecute()) {
                LOG.debug("Found Python executable from SDK: $sdkHome")
                return sdkPython.absolutePath
            }
        }

        LOG.warn("Python executable not found in Project SDK.")
        return null
    }

    // 缓存条目，包含安装状态和上次检查的时间戳
    private data class CacheEntry(val isInstalled: Boolean, val lastChecked: Long)
    
    // 模块安装状态缓存：Key = "sdkPath:moduleName", Value = CacheEntry
    private val moduleInstallCache = java.util.concurrent.ConcurrentHashMap<String, CacheEntry>()
    
    // 缓存有效期（毫秒），例如 60 秒
    private const val CACHE_TTL_MS = 60_000L

    /**
     * 检查指定的 Python 模块是否已安装。
     * 使用 TTL 缓存机制：
     * - 如果缓存存在且未过期，直接返回缓存结果（高性能）。
     * - 如果缓存不存在或已过期，执行 Python 命令检查，并更新缓存。
     *
     * @param project 当前项目
     * @param moduleName 模块名称（import 名称，例如 "pytest_yaml"）
     */
    fun isModuleInstalled(project: Project, moduleName: String): Boolean {
        val sdk = getPythonSdk(project) ?: return false
        val sdkPath = sdk.homePath ?: return false
        val cacheKey = "$sdkPath:$moduleName"
        val currentTime = System.currentTimeMillis()

        // 1. 检查缓存
        val cachedEntry = moduleInstallCache[cacheKey]
        if (cachedEntry != null) {
            if (currentTime - cachedEntry.lastChecked < CACHE_TTL_MS) {
                return cachedEntry.isInstalled
            }
        }

        // 2. 缓存失效或不存在，执行真实检查
        // 使用 -c "import module" 来检查模块是否存在
        val result = executePythonCommand(project, listOf("-c", "import $moduleName"), null)
        val isInstalled = (result != null)

        // 3. 更新缓存
        moduleInstallCache[cacheKey] = CacheEntry(isInstalled, currentTime)
        
        return isInstalled
    }

    /**
     * 尝试安装指定的 Python 包。
     *使用 CapturingProcessHandler 以支持取消操作并避免UI线程死锁。
     *
     * @param project 当前项目
     * @param packageName 包名称（pip install 名称）
     * @param indicator 后台任务的进度指示器，用于处理取消事件
     * @return 安装成功返回 true，否则返回 false
     */
    fun installModule(project: Project, packageName: String, indicator: ProgressIndicator): Boolean {
        val sdk = getPythonSdk(project)
        val pythonExecutable = findPythonExecutable(sdk) ?: return false

        val commandLine = GeneralCommandLine(pythonExecutable).apply {
            addParameters("-m", "pip", "install", packageName)
            project.basePath?.let { withWorkDirectory(it) }
            withRedirectErrorStream(true)
        }

        try {
            val handler = CapturingProcessHandler(commandLine)
            LOG.info("Running installation command: ${commandLine.commandLineString}")
            
            // 这个方法会阻塞直到进程结束，但它会响应 ProgressIndicator 的取消事件
            val output = handler.runProcessWithProgressIndicator(indicator)

            if (output.isCancelled) {
                LOG.info("Installation of '$packageName' was cancelled by user.")
                return false
            }

            return if (output.exitCode == 0) {
                LOG.info("Successfully installed '$packageName'. Output:\n${output.stdout}")
                moduleInstallCache.clear() // 清除缓存，以便下次检查能获取最新状态
                true
            } else {
                LOG.warn("Failed to install '$packageName'. Exit code: ${output.exitCode}. Output:\n${output.stdout.ifBlank { output.stderr }}")
                false
            }
        } catch (e: Exception) {
            LOG.error("Exception while installing '$packageName'", e)
            return false
        }
    }

    /**
     * 执行一个 Python 命令并捕获其标准输出。
     * @param project 当前项目。
     * @param command 要执行的 Python 命令参数列表（例如：`listOf("-c", "import os; print(os.getcwd())")`）。
     * @param workingDirectory 命令的执行目录。如果为 `null`，将尝试使用项目基础路径。
     * @return 命令的标准输出字符串（已去除首尾空白），如果执行失败或无输出则返回 `null`。
     */
    override fun executePythonCommand(
        project: Project,
        command: List<String>,
        workingDirectory: File? // 默认使用项目根目录
    ): String? {
        val pythonExecutable = findPythonExecutable(getPythonSdk(project))
        if (pythonExecutable == null) {
            LOG.warn("无法找到项目配置的 Python 可执行文件，跳过执行命令: $command")
            return null
        }

        // 确保工作目录存在且是一个目录
        if (workingDirectory != null && (!workingDirectory.exists() || !workingDirectory.isDirectory)) {
            LOG.warn("指定的工作目录不存在或不是一个目录: ${workingDirectory.absolutePath}")
            // 尝试回退到项目根目录，如果项目根目录也不存在，则可能导致命令失败
            val projectBaseDir = project.basePath?.let { File(it) }
            if (projectBaseDir != null && projectBaseDir.exists() && projectBaseDir.isDirectory) {
                LOG.info("回退到项目根目录: ${projectBaseDir.absolutePath}")
                return executePythonCommand(project, command, projectBaseDir)
            } else {
                LOG.error("无法找到有效的工作目录。")
                return null
            }
        }


        val processBuilder = ProcessBuilder(listOf(pythonExecutable) + command)
        workingDirectory?.let { processBuilder.directory(it) } // 设置工作目录
        processBuilder.redirectErrorStream(true) // 将错误流合并到标准输出，便于捕获

        try {
            val process = processBuilder.start()
            val reader = BufferedReader(InputStreamReader(process.inputStream))
            val output = StringBuilder()
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                output.append(line).append("\n")
            }
            val exitCode = process.waitFor() // 等待进程执行完毕

            if (exitCode == 0) {
                val result = output.toString().trim()
                LOG.debug("Python command '$command' executed successfully. Output: $result")
                return result
            } else {
                // 降级为 WARN，因为这通常意味着模块未安装，不应视为插件本身的错误
                LOG.warn("Python command '$command' execution failed with exit code $exitCode. Output: ${output.toString().trim()}")
            }
        } catch (e: Exception) {
            LOG.error("执行 Python 命令 '$command' 时发生异常: ${e.message}", e)
        }
        return null
    }
}