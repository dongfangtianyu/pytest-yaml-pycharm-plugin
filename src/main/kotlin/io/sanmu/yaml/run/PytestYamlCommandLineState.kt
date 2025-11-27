package io.sanmu.pytest.yaml.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.configurations.CommandLineState
import com.intellij.execution.configurations.GeneralCommandLine
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessHandlerFactory
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import java.nio.charset.StandardCharsets

/**
 * 定义如何将一个运行配置转换为一个实际可执行的命令行进程。
 *
 * 此类继承自 [CommandLineState]，它的核心任务是构建 [GeneralCommandLine] 对象，
 * 该对象包含了执行外部命令所需的所有信息：可执行文件路径、工作目录、环境变量、命令行参数等。
 *
 * @param environment 执行环境，由IDE提供。
 * @param configuration 我们的自定义运行配置 [PytestYamlRunConfiguration]，用于从中获取各种设置。
 */
class PytestYamlCommandLineState(
    environment: ExecutionEnvironment,
    private val configuration: PytestYamlRunConfiguration
) : CommandLineState(environment) {

    /**
     * 核心方法，负责创建并启动一个外部进程。
     * @return 一个 [ProcessHandler] 实例，用于与启动的进程进行交互（例如，读取输出、销毁进程）。
     * @throws ExecutionException 如果启动前的准备工作失败（例如，没有配置Python解释器）。
     */
    @Throws(ExecutionException::class)
    override fun startProcess(): ProcessHandler {
        // --- 1. 验证并获取Python解释器路径 ---
        val sdk = configuration.sdk
            ?: throw ExecutionException("运行配置中未选择任何Python解释器。")
        val pythonPath = sdk.homePath
            ?: throw ExecutionException("选择的Python解释器路径无效。")

        // --- 2. 构建命令行主体 ---
        val commandLine = GeneralCommandLine(pythonPath)
        commandLine.charset = StandardCharsets.UTF_8

        // --- 3. 设置工作目录 ---
        // PytestYamlRunConfiguration 中的 getWorkingDirectory() 方法已确保总能返回一个有效路径。
        commandLine.setWorkDirectory(configuration.workingDirectory)

        // --- 4. 设置环境变量 ---
        // 将运行配置中定义的环境变量以及父环境的变量都包含进来。
        val envs = configuration.envs
        val passParentEnvs = configuration.isPassParentEnvs



        // --- 5. 构建命令行参数 ---
        // 固定参数，使用 pytest 模块来运行
        commandLine.addParameters("-m", "pytest")

        // 添加用户在运行配置UI“附加参数”字段中输入的参数
        val additionalArguments = configuration.additionalArguments
        if (additionalArguments.isNotBlank()) {
            commandLine.addParameters(additionalArguments.split(" "))
        }

        // 添加测试目标文件路径
        // 我们从基类的 target.target 属性获取路径。
        val target = configuration.target.target
        if (target.isNotBlank()) {
            commandLine.addParameter(target)
        } else {
            // 这是一个保险措施，理论上 target 不应该为空。
            throw ExecutionException("测试目标文件未指定。")
        }


        // --- 6. 创建并启动进程 ---
        // 使用 ProcessHandlerFactory 来创建进程处理器，它会自动处理颜色高亮等终端特性。
        val processHandler = ProcessHandlerFactory.getInstance().createColoredProcessHandler(commandLine)
        // 附加一个监听器，当进程终止时，IDE能够正确地更新UI状态。
        ProcessTerminatedListener.attach(processHandler)
        return processHandler
    }
}
