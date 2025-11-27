package io.sanmu.pytest.yaml.run

import com.intellij.execution.ExecutionException
import com.intellij.execution.Executor
import com.intellij.execution.configurations.*
import com.intellij.execution.process.OSProcessHandler
import com.intellij.execution.process.ProcessHandler
import com.intellij.execution.process.ProcessTerminatedListener
import com.intellij.execution.runners.ExecutionEnvironment
import com.intellij.openapi.options.SettingsEditor
import com.intellij.openapi.project.Project
import com.intellij.openapi.projectRoots.Sdk
import com.intellij.util.execution.ParametersListUtil
import com.jetbrains.python.run.targetBasedConfiguration.PyRunTargetVariant
import com.jetbrains.python.testing.*
import java.nio.charset.StandardCharsets

// ================================================================================
// 1. 运行配置类型 (ConfigurationType)
// ================================================================================
/**
 * 定义了一个新的运行配置类型，它会在 "Run/Debug Configurations" 对话框中显示为一个可选项。
 */
class MyPytestRunnerType : ConfigurationTypeBase(
    "MyPytestRunnerType",                              // ID: 类型的唯一标识符
    "Pytest (Direct via -m)",                          // Name: 在UI上显示的名称
    "Run pytest directly using python -m pytest",      // Description: 在UI上显示的描述
    com.jetbrains.python.icons.PythonIcons.Python.PythonTests // Icon: 显示的图标
) {
    companion object {
        fun getInstance(): MyPytestRunnerType =
            ConfigurationTypeUtil.findConfigurationType(MyPytestRunnerType::class.java)
    }

    init {
        // 将对应的工厂(Factory)注册到此类型下
        addFactory(MyPytestRunnerFactory(this))
    }
}


// ================================================================================
// 2. 运行配置工厂 (ConfigurationFactory)
// ================================================================================
/**
 * 负责创建 [MyPytestRunnerConfiguration] 的实例。
 *
 * 这里有一个关键的实现技巧：
 * - 为了让我们的自定义 Configuration 能够继承并使用 [PyAbstractTestConfiguration] 的UI和通用字段，
 *   此类必须继承自 [PyAbstractTestFactory]。
 * - 但 [PyAbstractTestFactory] 的构造函数要求一个官方的 [PythonTestConfigurationType]，这与我们的自定义类型不符。
 * - 解决方案是：在构造时传入官方类型，但在 [getType] 方法中返回我们自己的自定义类型。
 *   这确保了在IDE序列化和反序列化配置时，能够正确地将配置与我们的工厂和类型关联起来，从而避免了IDE重启后配置变为 "Unknown" 的问题。
 */
class MyPytestRunnerFactory(private val myCustomType: ConfigurationType) :
    PyAbstractTestFactory<MyPytestRunnerConfiguration>(PythonTestConfigurationType.getInstance()) {

    companion object {
        const val id = "my-pytest-runner"
    }

    override fun createTemplateConfiguration(project: Project) = MyPytestRunnerConfiguration(project, this)

    override fun getId(): String = MyPytestRunnerFactory.id

    override fun getName(): String = "Pytest (direct via -m)"

    /**
     * 重写此方法，返回我们自定义的 ConfigurationType。
     * 这是确保IDE能够正确识别和保存此运行配置的关键。
     */
    override fun getType(): ConfigurationType {
        return myCustomType
    }

    // 父类的抽象方法，需要实现。对于基于文件路径的测试，我们不支持仅按类运行。
    override fun onlyClassesAreSupported(sdk: Sdk): Boolean = false
}


// ================================================================================
// 3. 运行配置 (RunConfiguration)
// ================================================================================
/**
 * 自定义的Pytest运行配置类。
 * 继承自 [PyAbstractTestConfiguration] 以复用其提供的标准UI元素（如Python解释器、工作目录、环境变量等）和持久化逻辑。
 */
class MyPytestRunnerConfiguration(project: Project, factory: MyPytestRunnerFactory) :
    PyAbstractTestConfiguration(project, factory) {

    /**
     * 创建并返回此配置的执行逻辑实例 [RunProfileState]。
     */
    override fun getState(executor: Executor, environment: ExecutionEnvironment): RunProfileState {
        return MyPytestRunnerProfileState(this, environment)
    }

    /**
     * 创建并返回此配置的设置编辑器UI。
     */
    override fun createConfigurationEditor(): SettingsEditor<PyAbstractTestConfiguration> {
        return MyPytestRunnerSettingsEditor(this)
    }

    /**
     * 获取此运行配置的工作目录。
     * 如果用户没有在配置中明确设置工作目录，则默认使用项目根目录。
     */
    override fun getWorkingDirectory(): String? {
        val wd = super.getWorkingDirectory()
        if (wd.isNullOrEmpty()) {
            return project.basePath ?: wd
        }
        return wd
    }

    // 禁用基于ID的测试，因为我们是按文件路径执行，不涉及复杂的测试节点ID。
    override fun isIdTestBased(): Boolean = false

    // 暂时禁用新的测试UI，以确保兼容性和稳定性。
    override fun isNewUiSupported(): Boolean = false
}


// ================================================================================
// 4. 运行配置设置编辑器 (SettingsEditor)
// ================================================================================
/**
 * 提供运行配置的编辑界面。
 * 这里直接复用了PyCharm内置的 [PyAbstractTestSettingsEditor] 和 [PyTestSharedForm]，
 * 以获得一个标准的Python测试配置UI。
 */
class MyPytestRunnerSettingsEditor(configuration: PyAbstractTestConfiguration) :
    PyAbstractTestSettingsEditor(PyTestSharedForm.create(configuration))


// ================================================================================
// 5. 运行状态 (RunProfileState)
// ================================================================================
/**
 * 定义如何将运行配置转换为一个实际可执行的命令行进程。
 */
class MyPytestRunnerProfileState(
    val configuration: MyPytestRunnerConfiguration,
    environment: ExecutionEnvironment
) : CommandLineState(environment) {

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
        val workDir = configuration.workingDirectory
        if (!workDir.isNullOrEmpty()) {
            commandLine.setWorkDirectory(workDir)
        }

        // --- 4. 设置环境变量 ---
        commandLine.environment.putAll(configuration.envs)
        commandLine.withParentEnvironmentType(
            if (configuration.isPassParentEnvs) GeneralCommandLine.ParentEnvironmentType.CONSOLE else GeneralCommandLine.ParentEnvironmentType.NONE
        )

        // --- 5. 构建命令行参数 ---
        // 固定参数: 使用 "python -m pytest" 方式启动
        commandLine.addParameters("-m", "pytest")

        // 添加用户在UI“附加参数”字段中输入的参数
        if (configuration.additionalArguments.isNotEmpty()) {
            commandLine.addParameters(ParametersListUtil.parse(configuration.additionalArguments))
        }

        // 添加测试目标文件或目录的路径
        if (configuration.target.targetType != PyRunTargetVariant.CUSTOM) {
            val targetPath = configuration.target.target
            if (!targetPath.isNullOrEmpty()) {
                commandLine.addParameter(targetPath)
            }
        }

        // --- 6. 创建并启动进程 ---
        val handler = OSProcessHandler(commandLine)
        ProcessTerminatedListener.attach(handler) // 确保进程结束后IDE能收到通知
        return handler
    }
}