package io.sanmu.pytest.yaml

import com.intellij.openapi.project.Project
import com.intellij.openapi.projectRoots.Sdk
import java.io.File

/**
 * [PythonUtil] 的接口，定义了与Python环境交互的契约。
 *
 * 使用接口而非直接依赖 [PythonUtil] object，使得在测试中可以轻松地
 * 使用模拟（Mock）对象来替代真实的Python环境，从而让测试更稳定、更快速，且不依赖于本地环境。
 */
interface IPythonUtil {
    /**
     * 获取当前项目的 Python SDK。
     * @param project 当前项目。
     * @return [Sdk] 实例，如果未配置则返回 `null`。
     */
    fun getPythonSdk(project: Project): Sdk?

    /**
     * 查找 Python 可执行文件的绝对路径。
     * @param sdk Python SDK 实例，可为 `null`。
     * @return Python 可执行文件的绝对路径字符串，如果找不到则返回 `null`。
     */
    fun findPythonExecutable(sdk: Sdk?): String?

    /**
     * 执行一个 Python 命令并捕获其标准输出。
     * @param project 当前项目。
     * @param command 要执行的 Python 命令参数列表。
     * @param workingDirectory 命令的执行目录。
     * @return 命令的标准输出字符串，如果执行失败或无输出则返回 `null`。
     */
    fun executePythonCommand(
        project: Project,
        command: List<String>,
        workingDirectory: File?
    ): String?
}
